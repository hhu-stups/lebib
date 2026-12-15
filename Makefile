default:
	python3 -m lebib stups.bib out/

.PHONY: snippets
snippets:
	python3 -m lebib --mode snippet stups.bib out/
