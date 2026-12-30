import re

from app.analysis.domain.contract import Achievement
from app.document.domain.page import Page

RULES: dict[str, list[tuple[str, int]]] = {
    "I.1": [
        (r"степен\w* (доктора|кандидата|phd)|доктор\w* философии|ученая степень", 3),
        (r"degree of doctor|doctor of philosophy|\bph\.? ?d\b", 3),
        (r"философия докторы|ғылыми дәреже|доктор\w* дәрежесі", 3),
        (r"диссертаци|dissertation|thesis", 1),
    ],
    "I.2": [
        (r"учен\w+ звани|ассоциированн\w+ профессор\w*|звани\w+ профессора", 3),
        (r"academic title|title of (associate )?professor", 3),
        (r"ғылыми ата[қғ]|қауымдастырылған профессор", 3),
    ],
    "I.5": [
        (r"олимпиад|хакатон|hackathon|olympiad", 3),
        (r"подготов\w+ (победител|призер|студент)|научн\w+ руководител\w+ команд", 2),
        (r"coach|mentor|supervis\w+ (of )?(the )?(student|team)", 2),
        (r"жетекшісі|жүлдегер|жеңімпаз", 2),
        (r"побед|приз[её]р|диплом (i|1|ii|2|iii|3) степени|\bplace\b|winner|конкурс|студен", 1),
    ],
    "I.6": [
        (r"академическ\w+ мобильност|academic mobility|академиялық ұтқырлық", 3),
        (r"приглаш[её]нн\w+ (лектор|профессор|преподавател)|visiting (lecturer|professor)", 3),
        (r"guest lectur|шақырылған (дәріскер|профессор|оқытушы)", 3),
        (r"erasmus|международн\w+ (проект|образовательн\w+ программ)|халықаралық жоба", 3),
    ],
    "I.7": [
        (r"повышени\w+ квалификации|переподготовк|стажировк", 3),
        (r"professional development|advanced training|internship", 3),
        (r"біліктілікті арттыру|біліктілігін арттыр|тағылымдама|қайта даярлау", 3),
        (r"\b\d{2,3} (академических )?(час|hours|сағат)|\b\d{2,3} academic hours", 2),
    ],
    "II.1": [
        (r"\bmoocs?\b|массов\w+ открыт\w+ онлайн|жаппай ашық онлайн", 3),
        (r"coursera|\bedx\b|udacity|futurelearn", 2),
        (r"видеолекци|видеоурок|video lectures?|бейнедәріс|бейнесабақ", 3),
        (r"электронн\w+ (курс|учебн\w+ ресурс)|e-course|электрондық (курс|оқу)", 3),
    ],
    "II.2": [
        (r"учебн\w+ пособи|учебник|методическ\w+ (рекомендаци|указани)", 3),
        (r"textbook|study guide|methodological guidelines", 3),
        (r"оқулық|оқу құралы|әдістемелік нұсқау", 3),
        (r"силлабус|syllabus|авторск\w+ курс|авторлық курс", 3),
        (r"\bisbn\b", 2),
    ],
    "III.1": [
        (r"методическ\w+ семинар|мастер-класс|тренинг", 3),
        (r"methodological seminar|master ?-?class|training workshop|workshop", 3),
        (r"әдістемелік семинар|шеберлік сыныб|шеберлік сағат", 3),
        (r"пров[её]л|conducted|өткізді", 1),
    ],
    "III.2": [
        (r"выступи\w+ с доклад|с докладом|участи\w+ в конференци|конференци", 3),
        (r"presented (a )?(paper|talk|report)|conference|speaker", 3),
        (r"баяндама|конференция", 3),
        (r"форум|forum", 2),
    ],
}
COMPILED = {
    code: [(re.compile(pattern), weight) for pattern, weight in rules]
    for code, rules in RULES.items()
}
MIN_SCORE = 3
YEAR = re.compile(r"(?<!\d)(19[5-9]\d|20[0-4]\d)(?!\d)")
ISSUE_LINE = re.compile(
    r"дата выдачи|выдан\w* \d|date of issue|issued on|берілген күні|берілді:"
    r"|рег\w*\. ?№|приказ|протокол|order no|minutes no|бұйры[қғ]|хаттама"
)


def _normalise(text: str) -> str:
    return re.sub(r"\s+", " ", text.lower()).strip()


def _best_line(lines: list[str], code: str) -> int:
    def score(index: int) -> int:
        window = " ".join(lines[index : index + 2])
        return sum(weight for pattern, weight in COMPILED[code] if pattern.search(window))

    return max(range(len(lines)), key=score)


def find_year(lines: list[str], anchor: int) -> int | None:
    preferred: list[tuple[int, int]] = []
    fallback: list[tuple[int, int]] = []
    for index, line in enumerate(lines):
        years = [int(y) for y in YEAR.findall(line)]
        if years:
            target = fallback if ISSUE_LINE.search(line) else preferred
            target.append((abs(index - anchor), max(years)))
    candidates = preferred or fallback
    return min(candidates, key=lambda c: c[0])[1] if candidates else None


class ReferenceExtractor:
    version = "reference-1"

    def extract(self, pages: list[Page]) -> list[Achievement]:
        best: tuple[int, str, Page] | None = None
        for page in pages:
            text = _normalise(page.text)
            for code, rules in COMPILED.items():
                score = sum(weight for pattern, weight in rules if pattern.search(text))
                if score >= MIN_SCORE and (best is None or score > best[0]):
                    best = (score, code, page)
        if best is None:
            return []
        _, code, page = best
        original = [line.strip() for line in page.text.splitlines() if line.strip()]
        lines = [_normalise(line) for line in original]
        anchor = _best_line(lines, code)
        year = find_year(lines, anchor)
        if year is None:
            others = [_normalise(x) for p in pages if p is not page for x in p.text.splitlines()]
            year = find_year(others, 0)
        passage = " ".join(original[anchor : anchor + 2])[:600]
        return [Achievement(criterion_code=code, year=year, page=page.number, passage=passage)]
