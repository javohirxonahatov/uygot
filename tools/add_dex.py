# -*- coding: utf-8 -*-
"""classes.dex ni aapt2 yaratgan APK (zip) ichiga qo'shadi.

Ishlatish:  python add_dex.py <kirish.apk> <classes.dex> <chiqish.apk>

Mavjud yozuvlar o'z siqish usulini saqlagan holda ko'chiriladi, so'ng dex
qo'shiladi. Shu tariqa aapt2 ataylab siqmagan resurslar siqilmagan qoladi.
"""
import shutil
import sys
import zipfile


def main():
    if len(sys.argv) != 4:
        print('Ishlatish: add_dex.py <kirish.apk> <classes.dex> <chiqish.apk>')
        return 1

    src, dex, dst = sys.argv[1], sys.argv[2], sys.argv[3]

    zin = zipfile.ZipFile(src, 'r')
    zout = zipfile.ZipFile(dst, 'w', zipfile.ZIP_DEFLATED)
    try:
        for info in zin.infolist():
            if info.filename == 'classes.dex':
                continue  # eskisi bo'lsa tashlab ketamiz
            data = zin.read(info.filename)
            # siqish usulini asl holicha saqlaymiz
            new = zipfile.ZipInfo(info.filename, date_time=info.date_time)
            new.compress_type = info.compress_type
            new.external_attr = info.external_attr
            zout.writestr(new, data)

        f = open(dex, 'rb')
        try:
            zout.writestr('classes.dex', f.read(), zipfile.ZIP_DEFLATED)
        finally:
            f.close()
    finally:
        zin.close()
        zout.close()

    print('qo\'shildi: classes.dex -> %s' % dst)
    return 0


if __name__ == '__main__':
    sys.exit(main())
