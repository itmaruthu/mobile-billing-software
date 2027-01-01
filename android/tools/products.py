"""Builds core/src/main/resources/products.tsv from the Open Food Facts family of open databases.

    python3 -I tools/products.py core/src/main/resources/products.tsv

Downloads about 1.6 GB and keeps packets with an Indian barcode (890) or marked as sold in India.
Data (c) Open Food Facts contributors, Open Database License 1.0. The result stays under that licence.
Ready-made extracts (tab separated, same column names) can be given after the output file instead.
"""
import csv, gzip, re, sys, urllib.request

ROOT = "https://openfoodfacts-ds.s3.eu-west-3.amazonaws.com/en.open%sfacts.org.products.csv.gz"
KINDS = ["food", "beauty", "products", "petfood"]
SMALL = {"and", "with", "in", "of", "for", "the", "no", "kg", "g", "ml", "l"}


def rows(paths):
    csv.field_size_limit(10**9)
    for p in paths or [ROOT % k for k in KINDS]:
        raw = urllib.request.urlopen(p) if p.startswith("https:") else open(p, "rb")
        if p.endswith(".gz"):
            raw = gzip.open(raw)
        yield from csv.DictReader((b.decode("utf-8", "replace") for b in raw), delimiter="\t", quoting=csv.QUOTE_NONE)


def valid(code):
    if not re.fullmatch(r"\d{8}|\d{12}|\d{13}", code) or code[0] == "2" and len(code) == 13:  # 2: a shop's own label
        return False
    if code.startswith("12345"):
        return False
    d = [int(c) for c in reversed(code)]
    return sum(d[0::2]) + 3 * sum(d[1::2]) and (sum(d[0::2]) + 3 * sum(d[1::2])) % 10 == 0


def tidy(s):
    s = re.sub(r"\s+", " ", s.replace("&amp;", "&").replace("&quot;", '"').replace("&#39;", "'")).strip(" -,.;:|/_*")
    if s.isupper() or s.islower():
        s = " ".join(w if any(c.isdigit() for c in w) else w.lower() if w.lower() in SMALL and i else w[:1].upper() + w[1:].lower()
                     for i, w in enumerate(s.split(" ")))
    return s


def size(q):
    m = re.fullmatch(r"(\d+(?:[.,]\d+)?)\s*(g|gm|gms|gram|grams|kg|kgs|ml|l|ltr|litre|liter|litres)\.?", q.strip().lower())
    if not m or float(m[1].replace(",", ".")) == 0:
        return ""
    n = m[1].replace(",", ".")
    u = m[2]
    return (n.rstrip("0").rstrip(".") if "." in n else n) + ("kg" if u[0] == "k" else "g" if u[0] == "g" else "ml" if u == "ml" else "l")


def main(out, paths):
    best = {}
    for r in rows(paths):
        code = (r.get("code") or "").strip()
        if not code.startswith("890") and "India" not in (r.get("countries_en") or "").split(","):
            continue
        name, brands = tidy(r.get("product_name") or ""), [tidy(b) for b in (r.get("brands") or "").split(",")]
        brand = brands[0]
        if not valid(code) or not 3 <= len(name) <= 70 or not re.search("[A-Za-z]{3}", name) or re.search(r"[^\x20-\x7eéèêàâçôûîöüäñ’‘–®™°]", name):
            continue
        flat = lambda s: re.sub("[^a-z0-9]", "", s.lower())
        known = any(len(flat(b)) > 2 and flat(b) in flat(name) for b in brands)  # "Britannia, Parle" on a Parle-G
        if not known and 2 <= len(brand) <= 25 and brand.isascii() and flat(brand) and flat(brand) not in flat(name):
            name = brand + " " + name
        elif not brand and " " not in name:
            continue  # "Biscuits" alone says nothing about the packet
        name = re.sub("[®™]", "", name)
        q = size(r.get("quantity") or "")
        if re.search(r"\d\s*(g|gm|gms|gram|grams|kg|ml|l|ltr|litre|liter)\b", name, re.I):  # what the name says wins
            q = ""
        seen = int(float(r.get("unique_scans_n") or 0))
        if code not in best or seen > best[code][0]:
            own = next((b for b in brands if len(flat(b)) > 2 and flat(b) in flat(name)), brand)
            best[code] = (seen, name, q, own if len(own) <= 30 and "\t" not in own else "")
    order = sorted(best.items(), key=lambda x: (-x[1][0], x[1][1].lower(), x[0]))  # most scanned first
    with open(out, "w", encoding="utf-8") as f:
        f.write("# Open Food Facts contributors, openfoodfacts.org, Open Database License 1.0. Made by tools/products.py\n")
        f.writelines(f"{c}\t{n}\t{q}\t{b}\n" for c, (_, n, q, b) in order)
    print(len(order), "products")


main(sys.argv[1], sys.argv[2:])
