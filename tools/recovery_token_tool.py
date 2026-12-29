#!/usr/bin/env python3
"""
AlKamel-Mokhtasar (الكامل-مختصر) — Owner One-Time Recovery Token Generator
-------------------------------------------------------------------------
Offline tool for the app owner to issue single-use, device-bound password
recovery tokens over WhatsApp without any server or internet connection.

Cryptographic scheme:
  - Asymmetric ECDSA P-256 (prime256v1 / secp256r1) with SHA-256 (DER signature).
  - Only the Public Key is compiled into the Android APK (`RecoveryConfig.kt`).
  - The Private Key stays strictly on the owner's machine (gitignored).
  - Token format: `AK1.<NONCE_HEX_16>.<EXPIRES_EPOCH_BASE36>.<DER_SIG_BASE64URL>`
  - Canonical signed string (UTF-8):
      `ALKAMEL-RECOVERY-V1|<NORMALIZED_DEVICE_ID>|<NONCE_HEX_UPPER>|<EXPIRES_EPOCH_SEC>`

Requirements:
  - Python 3.8+ and standard `openssl` CLI (no pip packages required).
"""

import argparse
import base64
import datetime as dt
import hashlib
import json
import os
import re
import secrets
import stat
import subprocess
import sys
import tempfile
import time
from pathlib import Path

TOKEN_PREFIX = "AK1"
CANONICAL_DOMAIN = "ALKAMEL-RECOVERY-V1"
BASE36_ALPHABET = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ"
DEVICE_ID_REGEX = re.compile(r"^AK-[0-9A-F]{4}-[0-9A-F]{4}-[0-9A-F]{4}-[0-9A-F]{4}$")


def encode_base36(number: int) -> str:
    if number <= 0:
        raise ValueError("Timestamp must be positive")
    chars = []
    value = number
    while value > 0:
        value, rem = divmod(value, 36)
        chars.append(BASE36_ALPHABET[rem])
    return "".join(reversed(chars))


def decode_base36(encoded: str) -> int:
    return int(encoded.strip(), 36)


def normalize_device_id(raw: str) -> str:
    return raw.strip().upper().replace(" ", "")


def canonical_payload(device_id: str, nonce_hex: str, expires_epoch_sec: int) -> bytes:
    text = f"{CANONICAL_DOMAIN}|{normalize_device_id(device_id)}|{nonce_hex.upper()}|{expires_epoch_sec}"
    return text.encode("utf-8")


def run_openssl(args: list[str], input_bytes: bytes | None = None) -> bytes:
    try:
        proc = subprocess.run(
            ["openssl", *args],
            input=input_bytes,
            stdout=subprocess.PIPE,
            stderr=subprocess.PIPE,
            check=True,
        )
        return proc.stdout
    except FileNotFoundError:
        sys.exit("Error: 'openssl' CLI was not found in PATH. Please install OpenSSL.")
    except subprocess.CalledProcessError as exc:
        err_msg = exc.stderr.decode("utf-8", errors="replace").strip()
        sys.exit(f"OpenSSL error: {err_msg}")


def load_ledger(ledger_path: Path) -> list[dict]:
    if not ledger_path.exists():
        return []
    try:
        data = json.loads(ledger_path.read_text(encoding="utf-8"))
        return data if isinstance(data, list) else []
    except Exception as exc:
        sys.exit(f"Error reading ledger file {ledger_path}: {exc}")


def save_ledger(ledger_path: Path, entries: list[dict]) -> None:
    ledger_path.parent.mkdir(parents=True, exist_ok=True)
    ledger_path.write_text(
        json.dumps(entries, indent=2, ensure_ascii=False) + "\n",
        encoding="utf-8",
    )


def cmd_init_keys(args: argparse.Namespace) -> None:
    keys_dir = Path(args.keys_dir)
    keys_dir.mkdir(parents=True, exist_ok=True)

    private_pem = keys_dir / "owner_private_key.pem"
    public_pem = keys_dir / "owner_public_key.pem"
    public_b64_file = keys_dir / "owner_public_key.spki.b64"

    if private_pem.exists() and not args.force:
        sys.exit(
            f"Private key already exists at {private_pem}. "
            "Use --force ONLY if you intentionally want to rotate keys (old APKs will not accept new keys)."
        )

    # Generate ECDSA P-256 (prime256v1) private key (PKCS#8 PEM)
    run_openssl(["ecparam", "-name", "prime256v1", "-genkey", "-noout", "-out", str(private_pem)])
    try:
        os.chmod(private_pem, stat.S_IRUSR | stat.S_IWUSR)
    except OSError:
        pass

    # Extract X.509 SPKI public key (PEM + DER -> Base64)
    run_openssl(["ec", "-in", str(private_pem), "-pubout", "-out", str(public_pem)])
    der_pub = run_openssl(["ec", "-in", str(private_pem), "-pubout", "-outform", "DER"])
    spki_b64 = base64.b64encode(der_pub).decode("ascii")
    public_b64_file.write_text(spki_b64 + "\n", encoding="utf-8")

    print("=" * 72)
    print("ECDSA P-256 Recovery Keypair Generated Successfully!")
    print(f"  Private key (KEEP SECRET, NEVER COMMIT): {private_pem}")
    print(f"  Public key PEM:                          {public_pem}")
    print(f"  Public key SPKI Base64:                  {public_b64_file}")
    print("=" * 72)
    print("\nCopy this constant into app/src/main/java/com/example/security/RecoveryConfig.kt:\n")
    print(f'    const val OWNER_RECOVERY_PUBLIC_KEY_SPKI_BASE64: String =\n        "{spki_b64}"')
    print()


def cmd_generate(args: argparse.Namespace) -> None:
    keys_dir = Path(args.keys_dir)
    private_pem = keys_dir / "owner_private_key.pem"
    ledger_path = keys_dir / "issued_tokens_log.json"

    if not private_pem.exists():
        sys.exit(
            f"Private key not found at {private_pem}. Run 'init-keys' first."
        )

    device_id = normalize_device_id(args.device_id)
    if not DEVICE_ID_REGEX.match(device_id):
        print(
            f"Warning: Device ID '{device_id}' does not match standard format AK-XXXX-XXXX-XXXX-XXXX.",
            file=sys.stderr,
        )

    if args.hours <= 0:
        sys.exit("Error: --hours must be greater than 0.")

    entries = load_ledger(ledger_path)
    existing_nonces = {entry.get("nonce", "").upper() for entry in entries}

    # Generate a unique 64-bit random nonce (16 uppercase hex chars) guaranteed unused
    while True:
        nonce_hex = secrets.token_hex(8).upper()
        if nonce_hex not in existing_nonces:
            break

    now_sec = int(time.time())
    expires_sec = now_sec + int(args.hours * 3600)
    expires_b36 = encode_base36(expires_sec)
    payload = canonical_payload(device_id=device_id, nonce_hex=nonce_hex, expires_epoch_sec=expires_sec)

    der_sig = run_openssl(["dgst", "-sha256", "-sign", str(private_pem)], input_bytes=payload)
    sig_b64url = base64.urlsafe_b64encode(der_sig).decode("ascii").rstrip("=")

    token = f"{TOKEN_PREFIX}.{nonce_hex}.{expires_b36}.{sig_b64url}"
    token_sha256 = hashlib.sha256(token.encode("utf-8")).hexdigest()

    issued_utc = dt.datetime.fromtimestamp(now_sec, tz=dt.timezone.utc).isoformat()
    expires_utc = dt.datetime.fromtimestamp(expires_sec, tz=dt.timezone.utc).isoformat()

    entries.append(
        {
            "issued_at_utc": issued_utc,
            "expires_at_utc": expires_utc,
            "expires_epoch_sec": expires_sec,
            "device_id": device_id,
            "nonce": nonce_hex,
            "token_sha256": token_sha256,
            "note": args.note or "",
        }
    )
    save_ledger(ledger_path, entries)

    print("=" * 72)
    print(f"Device ID:   {device_id}")
    print(f"Nonce:       {nonce_hex}")
    print(f"Expires UTC: {expires_utc} ({args.hours}h)")
    print("-" * 72)
    print("ONE-TIME RECOVERY TOKEN (send via WhatsApp):")
    print(token)
    print("=" * 72)


def cmd_verify(args: argparse.Namespace) -> None:
    keys_dir = Path(args.keys_dir)
    public_pem = keys_dir / "owner_public_key.pem"
    if not public_pem.exists():
        sys.exit(f"Public key not found at {public_pem}.")

    device_id = normalize_device_id(args.device_id)
    compact = "".join(args.token.split())
    parts = compact.split(".")
    if len(parts) != 4 or parts[0].upper() != TOKEN_PREFIX:
        sys.exit("INVALID: Malformed token structure.")

    nonce_hex = parts[1].upper()
    expires_sec = decode_base36(parts[2])
    sig_padded = parts[3] + "=" * ((4 - len(parts[3]) % 4) % 4)
    sig_bytes = base64.urlsafe_b64decode(sig_padded)

    payload = canonical_payload(device_id=device_id, nonce_hex=nonce_hex, expires_epoch_sec=expires_sec)

    with tempfile.NamedTemporaryFile(delete=False) as sig_file:
        sig_file.write(sig_bytes)
        sig_path = sig_file.name

    try:
        proc = subprocess.run(
            ["openssl", "dgst", "-sha256", "-verify", str(public_pem), "-signature", sig_path],
            input=payload,
            stdout=subprocess.PIPE,
            stderr=subprocess.PIPE,
        )
    finally:
        try:
            os.remove(sig_path)
        except OSError:
            pass

    if proc.returncode != 0:
        sys.exit("INVALID: Cryptographic signature mismatch (wrong Device ID or tampered token).")

    now_sec = int(time.time())
    expires_utc = dt.datetime.fromtimestamp(expires_sec, tz=dt.timezone.utc).isoformat()
    if now_sec > expires_sec:
        sys.exit(f"EXPIRED: Signature valid, but token expired at {expires_utc}.")

    print(f"VALID: Signature verified for {device_id} | Nonce={nonce_hex} | Expires={expires_utc}")


def cmd_list(args: argparse.Namespace) -> None:
    ledger_path = Path(args.keys_dir) / "issued_tokens_log.json"
    entries = load_ledger(ledger_path)
    if not entries:
        print("No recovery tokens have been issued yet.")
        return
    for idx, entry in enumerate(entries, start=1):
        print(
            f"{idx:3d}. {entry.get('issued_at_utc')} | {entry.get('device_id')} | "
            f"nonce={entry.get('nonce')} | expires={entry.get('expires_at_utc')} | "
            f"note={entry.get('note', '')}"
        )


def main() -> None:
    default_dir = str(Path(__file__).resolve().parent)
    parser = argparse.ArgumentParser(
        description="AlKamel-Mokhtasar Offline One-Time Recovery Token Generator"
    )
    sub = parser.add_subparsers(dest="command", required=True)

    p_init = sub.add_parser("init-keys", help="Generate ECDSA P-256 owner signing keypair")
    p_init.add_argument("--keys-dir", default=default_dir, help="Directory to store keys")
    p_init.add_argument("--force", action="store_true", help="Overwrite existing private key")
    p_init.set_defaults(func=cmd_init_keys)

    p_gen = sub.add_parser("generate", help="Generate a one-time recovery token for a user Device ID")
    p_gen.add_argument("--device-id", required=True, help="User Device ID (e.g. AK-1A2B-3C4D-5E6F-7A8B)")
    p_gen.add_argument("--hours", type=float, default=24.0, help="Token validity duration in hours (default: 24)")
    p_gen.add_argument("--note", default="", help="Optional note (e.g. user name / ticket)")
    p_gen.add_argument("--keys-dir", default=default_dir, help="Directory containing owner_private_key.pem")
    p_gen.set_defaults(func=cmd_generate)

    p_ver = sub.add_parser("verify", help="Verify a generated token locally against owner_public_key.pem")
    p_ver.add_argument("--device-id", required=True, help="User Device ID")
    p_ver.add_argument("--token", required=True, help="Recovery token string")
    p_ver.add_argument("--keys-dir", default=default_dir, help="Directory containing owner_public_key.pem")
    p_ver.set_defaults(func=cmd_verify)

    p_list = sub.add_parser("list", help="List previously issued recovery tokens")
    p_list.add_argument("--keys-dir", default=default_dir, help="Directory containing issued_tokens_log.json")
    p_list.set_defaults(func=cmd_list)

    args = parser.parse_args()
    args.func(args)


if __name__ == "__main__":
    main()
