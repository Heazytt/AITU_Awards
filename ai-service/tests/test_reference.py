from app.analysis.usecase.extractors.reference import ReferenceExtractor
from app.document.domain.page import Page


def extract(*texts: str):
    pages = [Page(number, text, used_ocr=False) for number, text in enumerate(texts, 1)]
    return ReferenceExtractor().extract(pages)


def test_achievement_year_is_not_the_issue_year():
    found = extract(
        "Certificate\nadvanced training, 72 hours\ncompleted in May 2023\nDate of issue: 10.01.2024"
    )
    assert (found[0].criterion_code, found[0].year) == ("I.7", 2023)


def test_issue_year_is_used_when_there_is_no_other_year():
    assert extract("Учебное пособие\nПротокол № 4 от 2022 года")[0].year == 2022


def test_page_and_passage_point_to_the_source():
    found = extract("Титульный лист", "Прочее\nпровел мастер-класс для преподавателей\n2024 год")
    assert found[0].page == 2
    assert "мастер-класс" in found[0].passage


def test_kazakh_document():
    assert extract("Әдістемелік семинар өткізді\n2025 жыл")[0].criterion_code == "III.1"


def test_unrelated_document_gives_no_suggestion():
    assert extract("Справка с места работы\n2025 год") == []
