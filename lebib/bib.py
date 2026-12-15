import logging

import bibtexparser
from bibtexparser.library import Library
from bibtexparser.middlewares import NormalizeFieldKeys
from bibtexparser.middlewares.names import parse_single_name_into_parts, split_multiple_persons_names
from bibtexparser.model import Entry
from pylatexenc.latex2text import LatexNodes2Text

# As in biblatex, these fields are not LaTeX.
VERBATIM_FIELDS = {"url", "doiurl", "doi"}

_log = logging.getLogger(__name__)
_latex = LatexNodes2Text()


def read(filename):
    """Parse a BibTeX file into a list of normalized entry dicts."""
    library = bibtexparser.parse_file(filename, append_middleware=[NormalizeFieldKeys()])
    for failed in library.failed_blocks:
        _log.warning("%s, line %d: %s", filename, failed.start_line + 1, failed.error)
    return [normalize(e) for e in library.entries]


def normalize(raw):
    """Convert LaTeX fields to plain text and bring the fields used for rendering into a uniform shape."""
    fields = {f.key: f.value for f in raw.fields}
    entry = {key: value if key in VERBATIM_FIELDS else _text(value) for key, value in fields.items()}
    entry.update(
        citekey=raw.key,
        type=fields.get("type", raw.entry_type).lower(),
        title=entry.get("title", "").removesuffix("."),
        author=_names(fields.get("author", "")),
        editor=_names(fields.get("editor", "")),
        year=int(entry["year"]) if entry.get("year", "").isdigit() else None,
        abstract=_paragraphs(fields.get("abstract", "")),
        stupskeywords=[k.strip().lower() for k in entry.get("stupskeywords", "").split(",")],
        bibtex=_bibtex(raw),
    )
    return entry


def _bibtex(raw):
    """The entry as BibTeX, without the abstract and the STUPS* fields."""
    fields = [f for f in raw.fields if f.key != "abstract" and not f.key.startswith("stups")]
    return bibtexparser.write_string(Library([Entry(raw.entry_type, raw.key, fields)])).strip()


def _text(value):
    return " ".join(_latex.latex_to_text(value).split())


def _paragraphs(value):
    return "\n\n".join(_text(p) for p in value.split("\n\n"))


def _names(value):
    return [_text(parse_single_name_into_parts(name).merge_first_name_first)
            for name in split_multiple_persons_names(value)]
