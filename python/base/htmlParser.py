# Minimal stand-in for the htmlParser helper some py sources import.
# Phase 1: css-selector based jsoup() on top of BeautifulSoup.
# jsonpath/xpath-heavy sources are phase 2.
from bs4 import BeautifulSoup


class _Jsoup:
    def __init__(self, text):
        self.soup = BeautifulSoup(text or "", "html.parser")

    def select(self, selector):
        return [el.get_text(strip=True) for el in self.soup.select(selector)]

    def attr(self, selector, name):
        el = self.soup.select_one(selector)
        return el.get(name, "") if el else ""


def jsoup(text):
    return _Jsoup(text)
