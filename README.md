# LeBib

## Usage

```console
$ pip install -r requirements.txt
$ python -m lebib -h
usage: python -m lebib [-h] [-m {full,snippet}] [-nt] bibfile output_dir
```

## Lists

A list is generated for all publications, for each year and for each author
and keyword in [settings.py](lebib/settings.py).

## BibTeX

All fields are LaTeX, except `url` and `doi`. Paragraphs of an abstract are
separated by a blank line. The number of pages of a whole work goes into
`pagetotal`.

Springer requires self-archived versions to link to the published version.
For entries with a Springer DOI (`10.1007/...`) and a PDF on the server, the
notice "The final authenticated version is available online at ..." is added
automatically.

## Styling

The generated HTML is styled by [resources/lebib.css](resources/lebib.css). All
rules are scoped below the `.lebib` wrapper class, so the snippets can be
embedded into the TYPO3 pages of the HHU without clashing with the site theme.
The stylesheet is inlined into every generated file and additionally written to
`lebib.css` in the output directory, so it can also be included globally.

Each entry shows a small type badge (Journal, Conference, Workshop, ...).
Contributions to workshops and seminars are detected from their `booktitle`;
to set the badge explicitly, add e.g. `STUPSTYPE = {Workshop}` to the entry.

## Mapping names to URLs

Author names can be associated with a URL which are used to add a link to the
names in the generated HTML. The name to URL map is defined in [settings.py](lebib/settings.py).

## Dependencies

See [requirements.txt](requirements.txt).
