import argparse
import logging
import string
from pathlib import Path

from . import bib, pdfs, settings
from .render import CSS, render

FILE_NAME_CHARS = set(string.ascii_lowercase + string.digits)


def main():
    logging.basicConfig(format="%(levelname)s: %(message)s")
    args = parse_args()

    entries = bib.read(args.bibfile)
    pdf_files = pdfs.listing(settings.PDF_URL)
    out = Path(args.output_dir)
    out.mkdir(parents=True, exist_ok=True)
    for name, selected in get_lists(entries).items():
        html = render(selected, pdf_files, page=args.mode == "full", toc=args.toc)
        (out / f"{file_name(name)}.html").write_text(html, encoding="ascii")
    (out / "lebib.css").write_text(CSS, encoding="utf-8")


def parse_args():
    parser = argparse.ArgumentParser(prog="python -m lebib", description="LeBib: BibTeX to HTML transformer.")
    parser.add_argument("bibfile")
    parser.add_argument("output_dir")
    parser.add_argument("-m", "--mode", choices=["full", "snippet"], default="snippet",
                        help="'full' for an HTML document or 'snippet' for a fragment")
    parser.add_argument("-nt", "--no-toc", dest="toc", action="store_false")
    return parser.parse_args()


def get_lists(entries):
    """Map each list name to its entries: all, per author, per year and per keyword. Empty lists are dropped."""
    years = sorted({e["year"] for e in entries if e["year"]})
    lists = {"all": entries}
    lists |= {a: [e for e in entries if any(a in n.lower() for n in e["author"])] for a in settings.AUTHORS}
    lists |= {str(y): [e for e in entries if e["year"] == y] for y in years}
    lists |= {k: [e for e in entries if k in e["stupskeywords"]] for k in settings.KEYWORDS}
    return {name: selected for name, selected in lists.items() if selected}


def file_name(name):
    return "".join(c if c in FILE_NAME_CHARS else "_" for c in name)


if __name__ == "__main__":
    main()
