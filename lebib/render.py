import itertools
from pathlib import Path

from jinja2 import Environment, FileSystemLoader

from . import formatting, settings

RESOURCES = Path(__file__).parent.parent / "resources"
CSS = (RESOURCES / "lebib.css").read_text(encoding="utf-8")
_templates = Environment(loader=FileSystemLoader(RESOURCES), autoescape=True, trim_blocks=True, lstrip_blocks=True)


def render(entries, pdfs, page=False, toc=True):
    newest_first = sorted(entries, key=lambda e: -(e["year"] or 0))
    years = [(year, [_show(e, pdfs) for e in group])
             for year, group in itertools.groupby(newest_first, key=lambda e: e["year"])]
    template = _templates.get_template("page.html.j2" if page else "list.html.j2")
    html = template.render(years=years, toc=toc and len(years) > 1, css=CSS)
    # The web server sends no charset, so non-ASCII characters are written as &#...;
    return html.encode("ascii", "xmlcharrefreplace").decode("ascii")


def _show(entry, pdfs):
    pdf = entry["citekey"] + ".pdf"
    doi = formatting.doi_link(entry)
    return {
        "citekey": entry["citekey"],
        "label": formatting.label(entry),
        "title": entry["title"],
        "authors": [(name, settings.AUTHOR_URLS.get(name)) for name in entry["author"]],
        "venue": formatting.venue(entry),
        "pdf": f"{settings.PDF_URL}/{pdf}" if pdf in pdfs else None,
        "doi": doi,
        "url": formatting.link(entry),
        "abstract": entry["abstract"],
        "notice": doi if formatting.springer_notice(entry, pdf in pdfs) else None,
        "bibtex": entry["bibtex"],
    }
