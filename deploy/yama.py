"""Güncellemeyi küçük göndermek için: jar'ın sadece değişen kısmını taşır.

Jar'ın ~60 MB'ı kütüphaneler (BOOT-INF/lib), bunlar nadiren değişir. Bu betik:

  py deploy/yama.py yap  <yeni.jar> <sunucudaki-kutuphaneler.txt> <yama.zip>
      Sunucuda zaten olan kütüphaneleri dışarıda bırakan küçük bir yama hazırlar.

  python3 yama.py liste  <eski.jar>
      (Sunucuda) eski jar'daki kütüphanelerin listesini yazar.

  python3 yama.py uygula <eski.jar> <yama.zip> <yeni.jar>
      (Sunucuda) yamayı eski jar'daki kütüphanelerle birleştirip yeni jar'ı kurar.

Kütüphane listesi değişmişse (yeni bağımlılık) yamaya o kütüphaneler de girer.
"""
import sys
import zipfile

LIB = "BOOT-INF/lib/"
INDEX = "BOOT-INF/classpath.idx"


def copy(src, dst, info):
    # Sıkıştırma biçimi korunur: Spring Boot iç jar'ların sıkıştırılmamış (STORED) olmasını ister
    dst.writestr(info, src.read(info.filename), compress_type=info.compress_type)


def liste(eski):
    with zipfile.ZipFile(eski) as z:
        for name in z.namelist():
            if name.startswith(LIB) and not name.endswith("/"):
                print(name)


def yap(yeni, liste_dosyasi, cikti):
    with open(liste_dosyasi, encoding="utf-8") as f:
        sunucuda = {line.strip() for line in f if line.strip()}
    atlanan = 0
    with zipfile.ZipFile(yeni) as src, zipfile.ZipFile(cikti, "w") as dst:
        for info in src.infolist():
            if info.filename in sunucuda:
                atlanan += 1
                continue
            copy(src, dst, info)
    print(f"yama hazır, sunucudan alınacak kütüphane: {atlanan}")


def uygula(eski, yama, yeni):
    with zipfile.ZipFile(yama) as p:
        names = set(p.namelist())
        gerekli = [line.strip().strip('"').removeprefix("- ").strip('"')
                   for line in p.read(INDEX).decode("utf-8").splitlines() if line.strip()]
    gerekli = [g for g in gerekli if g.startswith(LIB)]
    with zipfile.ZipFile(eski) as old, zipfile.ZipFile(yama) as p, zipfile.ZipFile(yeni, "w") as out:
        eski_isimler = set(old.namelist())
        eksik = [g for g in gerekli if g not in names and g not in eski_isimler]
        if eksik:
            sys.exit("Eksik kütüphane var, tam jar gönderilmeli: " + ", ".join(eksik[:5]))
        for info in p.infolist():
            # Kütüphanelerden önceki girişler (META-INF, loader, classes) yamadan aynen gelir
            if not info.filename.startswith(LIB) or info.filename == LIB:
                copy(p, out, info)
        for g in gerekli:
            source = p if g in names else old
            copy(source, out, source.getinfo(g))
    print("yeni jar hazır:", len(gerekli), "kütüphane")


if __name__ == "__main__":
    komut, *args = sys.argv[1:]
    {"liste": liste, "yap": yap, "uygula": uygula}[komut](*args)
