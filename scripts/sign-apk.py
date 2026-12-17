"""Re-signs an APK with your own release key (APK Signature Scheme v2, RSA + SHA-256).
Useful when CI built the APK with its throwaway debug key and the signing secrets are not set.
Usage: python3 scripts/sign-apk.py release.jks PASSWORD ALIAS in.apk out.apk
Needs: pip install cryptography. Check the result with: apksigner verify -v out.apk
"""
import hashlib
import struct
import sys

from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import padding
from cryptography.hazmat.primitives.serialization import pkcs12

MAGIC = b"APK Sig Block 42"
V2_ID = 0x7109871A
ALG_RSA_PKCS1_SHA256 = 0x0103
CHUNK = 1024 * 1024


def u32(n): return struct.pack("<I", n)
def u64(n): return struct.pack("<Q", n)
def lp(b): return u32(len(b)) + b


def find_eocd(data):
    # EOCD is at least 22 bytes; comment up to 65535 bytes.
    for i in range(len(data) - 22, max(-1, len(data) - 22 - 65536), -1):
        if data[i:i + 4] == b"PK\x05\x06":
            comment_len = struct.unpack("<H", data[i + 20:i + 22])[0]
            if i + 22 + comment_len == len(data):
                return i
    raise ValueError("EOCD not found")


def chunked_digest(sections):
    digests = []
    for sec in sections:
        for off in range(0, len(sec), CHUNK):
            chunk = sec[off:off + CHUNK]
            digests.append(hashlib.sha256(b"\xa5" + u32(len(chunk)) + chunk).digest())
    return hashlib.sha256(b"\x5a" + u32(len(digests)) + b"".join(digests)).digest()


def main(ks_path, password, _alias, src, dst):
    key, cert, _ = pkcs12.load_key_and_certificates(open(ks_path, "rb").read(), password.encode())
    cert_der = cert.public_bytes(serialization.Encoding.DER)
    pub_der = key.public_key().public_bytes(serialization.Encoding.DER, serialization.PublicFormat.SubjectPublicKeyInfo)

    data = open(src, "rb").read()
    eocd_off = find_eocd(data)
    cd_size, cd_off = struct.unpack("<II", data[eocd_off + 12:eocd_off + 20])
    central_dir = data[cd_off:cd_off + cd_size]
    eocd = bytearray(data[eocd_off:])

    # Strip an existing signing block, if any.
    entries_end = cd_off
    if data[cd_off - 16:cd_off] == MAGIC:
        block_size = struct.unpack("<Q", data[cd_off - 24:cd_off - 16])[0]
        entries_end = cd_off - (block_size + 8)
        assert struct.unpack("<Q", data[entries_end:entries_end + 8])[0] == block_size, "bad signing block"
    entries = data[:entries_end]

    # Digest is computed as if the central directory started right after the entries.
    eocd_for_digest = bytearray(eocd)
    eocd_for_digest[16:20] = u32(len(entries))
    digest = chunked_digest([entries, central_dir, bytes(eocd_for_digest)])

    signed_data = (
        lp(lp(u32(ALG_RSA_PKCS1_SHA256) + lp(digest)))  # digests
        + lp(lp(cert_der))                               # certificates
        + lp(b"")                                        # additional attributes
    )
    signature = key.sign(signed_data, padding.PKCS1v15(), hashes.SHA256())
    signer = lp(signed_data) + lp(lp(u32(ALG_RSA_PKCS1_SHA256) + lp(signature))) + lp(pub_der)
    v2_value = lp(lp(signer))

    pair = u32(V2_ID) + v2_value
    pairs = u64(len(pair)) + pair
    block_size = len(pairs) + 8 + 16  # pairs + trailing size + magic
    block = u64(block_size) + pairs + u64(block_size) + MAGIC

    new_cd_off = len(entries) + len(block)
    eocd[16:20] = u32(new_cd_off)
    with open(dst, "wb") as f:
        f.write(entries + block + central_dir + bytes(eocd))
    print("signed", dst)


if __name__ == "__main__":
    main(*sys.argv[1:6])
