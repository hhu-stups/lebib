import re
from urllib.parse import unquote

PARTS_OF_A_BOOK = {"inproceedings", "incollection"}
SPRINGER_DOI_PREFIX = "10.1007/"

_SERIES = ["series", "volume", "number", "publisher"]
_THESIS = ["school", "institution"]
_REPORT = ["institution", "number"]

VENUE_FIELDS = {
    "inproceedings": ["booktitle", "editor", *_SERIES],
    "incollection": ["booktitle", "editor", *_SERIES],
    "proceedings": ["editor", *_SERIES],
    "article": ["journal", "journaltitle", "volume", "number", "publisher"],
    "book": ["publisher"],
    "mastersthesis": _THESIS,
    "mathesis": _THESIS,
    "phdthesis": _THESIS,
    "thesis": _THESIS,
    "report": _REPORT,
    "techreport": _REPORT,
}

TYPE_LABELS = {
    "article": "Journal",
    "inproceedings": "Conference",
    "incollection": "Book Chapter",
    "proceedings": "Proceedings",
    "book": "Book",
    "mastersthesis": "Master Thesis",
    "mathesis": "Master Thesis",
    "phdthesis": "PhD Thesis",
    "thesis": "Thesis",
    "report": "Report",
    "techreport": "Technical Report",
    "unpublished": "Unpublished",
    "misc": "Misc",
}


def label(entry):
    if entry.get("stupstype"):
        return entry["stupstype"]
    if entry["type"] in PARTS_OF_A_BOOK:
        booktitle = entry.get("booktitle", "").lower()
        if "workshop" in booktitle:
            return "Workshop"
        if "seminar" in booktitle:
            return "Seminar"
    return TYPE_LABELS.get(entry["type"], "")


def venue(entry):
    fields = {**entry, "editor": editors(entry["editor"])}
    parts = [fields.get(f) for f in VENUE_FIELDS.get(entry["type"], [])] + [pages(entry), entry["year"]]
    text = ", ".join(str(p) for p in parts if p)
    return "In " + text if entry["type"] in PARTS_OF_A_BOOK else text


def editors(names):
    if not names:
        return None
    return ", ".join(names) + (" (eds.)" if len(names) > 1 else " (ed.)")


def pages(entry):
    if entry.get("pagetotal"):
        return f"{entry['pagetotal']} pages"
    if not entry.get("pages"):
        return None
    first, dash, last = (p.strip() for p in entry["pages"].replace("-", "–").partition("–"))
    if not dash or first == last:
        return f"p. {first}"
    if not last:
        return f"pp. {first} ff."
    return f"pp. {first}–{last}"


def doi_link(entry):
    return "https://doi.org/" + entry["doi"] if entry.get("doi") else None


def springer_notice(entry, has_pdf):
    """Springer requires self-archived versions to link to the published version."""
    return has_pdf and entry.get("doi", "").startswith(SPRINGER_DOI_PREFIX)


def link(entry):
    """The url of the entry, unless it points to the same DOI as doi_link()."""
    url = entry.get("url")
    if url and _doi(url) and _doi(url) == _doi(doi_link(entry)):
        return None
    return url


def _doi(url):
    match = re.match(r"https?://(?:dx\.)?doi\.org/(.+)", url or "", re.IGNORECASE)
    return unquote(match[1]).lower() if match else None
