import urllib.request
from html.parser import HTMLParser
from urllib.parse import unquote


def listing(url):
    """Return the names of all PDF files linked from the directory listing at url."""
    links = _Links()
    with urllib.request.urlopen(url + "/", timeout=60) as response:
        links.feed(response.read().decode())
    return {unquote(href) for href in links.hrefs if href.endswith(".pdf")}


class _Links(HTMLParser):
    def __init__(self):
        super().__init__()
        self.hrefs = []

    def handle_starttag(self, tag, attrs):
        if tag == "a":
            self.hrefs.append(dict(attrs).get("href", ""))
