# Prusament PETG Prusa Orange factory tag

The owner read the factory OpenPrintTag on their own spool on 2026-11-26
using spooltag’s **Lecture brute** on a Fairphone 6. The image is the
full 320 bytes of an ICODE SLIX2 tag (80 blocks of 4 bytes), with UID
`E00401086625DA8E` in MSB-first order and no locked blocks.

SHA-256 `6c27091fe8be7aecfccb273837abaa1e35436ace5d92c2f5314a9e6a6ecbb215`

The regression tests cover the factory NDEF layout, decoded material
fields, byte-for-byte main-section re-encoding, block boundaries for
an auxiliary update, and password-free reuse with the URI preserved.
The app test resources contain an identical copy for the tag session tests.
