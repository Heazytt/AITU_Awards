from dataclasses import dataclass


@dataclass(frozen=True)
class Doc:
    id: str
    split: str
    lang: str
    code: str | None
    year: int | None
    page: int | None
    pages: tuple[str, ...]


DOCS = [
    Doc("d01", "dev", "ru", "I.7", 2025, 1, ("""СЕРТИФИКАТ
Настоящий сертификат подтверждает, что
Ахметова Динара Сериковна
прошла курс повышения квалификации
«Цифровая педагогика в высшей школе»
в объеме 72 академических часов
с 10 по 28 марта 2025 года
г. Астана
Рег. № 1184-ПК""",)),
    Doc("d02", "dev", "kk", "III.1", 2024, 1, ("""АЛҒЫС ХАТ
Астана қаласындағы университеттің оқытушысы
Нұрғалиев Бауыржан Ерболұлы
2024 жылғы 15 қарашада өткен
«Белсенді оқыту әдістері» атты
республикалық әдістемелік семинарды өткізгені үшін
алғыс білдіріледі.
Берілген күні: 20.01.2025""",)),
    Doc("d03", "dev", "en", "III.2", 2023, 2, ("""International Forum on Higher Education
Book of materials
Almaty, Kazakhstan
Organising committee and list of partners
""", """CERTIFICATE OF PARTICIPATION
This is to certify that
Aliya Bekova
presented a paper entitled
"Peer assessment in programming courses"
at the International Conference on Teaching and Learning
held on 12-14 October 2023
Date of issue: 5 February 2024""")),
    Doc("d04", "dev", "ru", "II.2", 2022, 2, ("""МИНИСТЕРСТВО НАУКИ И ВЫСШЕГО ОБРАЗОВАНИЯ
РЕСПУБЛИКИ КАЗАХСТАН
Сергеев П. А.
ВВЕДЕНИЕ В БАЗЫ ДАННЫХ
Астана""", """УДК 004.65
Сергеев П. А. Введение в базы данных:
учебное пособие. Астана, 2022. 184 с.
ISBN 978-601-00-0000-1
Рекомендовано к изданию Ученым советом
Протокол № 4 от 21 декабря 2021 года""")),
    Doc("d05", "dev", "kk", "I.5", 2025, 1, ("""ДИПЛОМ
II дәрежелі диплом
«Astana Code» студенттік хакатонында
жүлделі орын алған команданың жетекшісі
Оспанова Гүлмира Қайратқызы
марапатталады
Астана, 2025 жыл""",)),
    Doc("d06", "dev", "en", "II.1", 2024, 1, ("""COURSE LAUNCH CONFIRMATION
This letter confirms that the online course
"Foundations of Data Analysis"
by Timur Kassymov was published as a MOOC
on the Coursera platform in September 2024.
Enrolled learners: 1 250
Letter issued on 3 March 2025""",)),
    Doc("d07", "dev", "ru", None, None, None, ("""СПРАВКА
Дана Ибраеву Асхату Маратовичу в том, что он
работает в университете в должности
старшего преподавателя на полную ставку.
Справка дана для предъявления по месту требования.
Дата выдачи: 14.02.2025""",)),
    Doc("d08", "dev", "en", "I.6", 2023, 1, ("""CONFIRMATION OF TEACHING MOBILITY
We confirm that Saule Omarova
taught as a visiting lecturer at our university
under the Erasmus+ programme
from 6 to 17 November 2023
and delivered 12 hours of lectures.""",)),
    Doc("h01", "heldout", "kk", "I.7", 2024, 1, ("""СЕРТИФИКАТ
Осы сертификат
Сейтқали Әсел Мұратқызына
«Жасанды интеллектті оқу үдерісінде қолдану»
тақырыбындағы біліктілікті арттыру курсын
72 сағат көлемінде аяқтағаны үшін берілді.
Оқу мерзімі: 2024 жылғы 3-21 маусым
Тіркеу № 0457""",)),
    Doc("h02", "heldout", "kk", "II.2", 2023, 2, ("""ҚАЗАҚСТАН РЕСПУБЛИКАСЫНЫҢ
ҒЫЛЫМ ЖӘНЕ ЖОҒАРЫ БІЛІМ МИНИСТРЛІГІ
Жұмабаев Қ. Т.
АЛГОРИТМДЕР ЖӘНЕ ДЕРЕКТЕР ҚҰРЫЛЫМЫ
Астана""", """ӘОЖ 004.42
Жұмабаев Қ. Т.
Алгоритмдер және деректер құрылымы:
оқу құралы. Астана, 2023. 156 б.
ISBN 978-601-00-0000-2
Университеттің Ғылыми кеңесі ұсынған
2022 жылғы 30 қарашадағы № 5 хаттама""")),
    Doc("h03", "heldout", "kk", "I.6", 2025, 1, ("""АНЫҚТАМА
Тілеубергенова Маржан Асқарқызы
2025 жылғы ақпан айында Гданьск университетінде
академиялық ұтқырлық бағдарламасы бойынша
дәріс оқығанын растаймыз.
Барлығы 16 сағат аудиториялық сабақ өткізілді.""",)),
    Doc("h04", "heldout", "kk", "III.2", 2024, 1, ("""СЕРТИФИКАТ
Қуанышбеков Ержан Нұрланұлы
«Білім берудегі цифрлық шешімдер» атты
халықаралық ғылыми-практикалық конференцияға қатысып,
«Бағдарламалауды жоба арқылы оқыту»
тақырыбында баяндама жасады.
Шымкент, 18 сәуір 2024 жыл""",)),
    Doc("h05", "heldout", "kk", None, None, None, ("""ЖҰМЫС ОРНЫНАН АНЫҚТАМА
Берілді: Әбдірахман Жанар Болатқызы
университетте аға оқытушы лауазымында
толық жұмыс күнімен еңбек етеді.
Анықтама талап етілген жерге ұсыну үшін берілді.
Берілген күні: 11.03.2025""",)),
    Doc("h06", "heldout", "kk", "I.1", 2022, 1, ("""ДИПЛОМ
Диссертациялық кеңестің шешімімен
Төлегенова Айнұр Ғалымқызына
8D061 «Ақпараттық жүйелер» мамандығы бойынша
философия докторы (PhD) дәрежесі берілді.
2022 жылғы 27 мамыр
Нұр-Сұлтан қаласы""",)),
    Doc("h07", "heldout", "ru", "I.5", 2024, 1, ("""БЛАГОДАРСТВЕННОЕ ПИСЬМО
Организационный комитет республиканской
студенческой олимпиады по информатике
благодарит Ким Елену Викторовну
за подготовку команды, занявшей первое место.
Олимпиада проходила 22-24 апреля 2024 года
в г. Караганда.""",)),
    Doc("h08", "heldout", "ru", "II.1", 2025, 1, ("""АКТ О РАЗМЕЩЕНИИ
Настоящим подтверждается, что курс
видеолекций «Операционные системы» (14 занятий),
автор Мусин Р. К., размещен на образовательной
платформе университета и доступен студентам
с осеннего семестра 2025 года.
Дата выдачи: 12.01.2026""",)),
    Doc("h09", "heldout", "ru", "III.1", 2023, 2, ("""ПРОГРАММА
Неделя педагогического мастерства
Место проведения: главный корпус, конференц-зал
Регистрация участников: 09:00
Открытие: 09:30""", """СЕРТИФИКАТ
выдан Литвиновой Ольге Андреевне
за проведение мастер-класса
«Как оценивать командные проекты»
для преподавателей университета
17 мая 2023 года""")),
    Doc("h10", "heldout", "ru", "I.2", 2021, 1, ("""АТТЕСТАТ
Решением Комитета по обеспечению качества
в сфере науки и высшего образования
Жаксыбекову Нурлану Амангельдиевичу
присвоено ученое звание
ассоциированного профессора (доцента)
по направлению «Информатика»
Приказ № 612 от 9 июля 2021 года""",)),
    Doc("h11", "heldout", "ru", None, None, None, ("""ЗАЯВЛЕНИЕ
Прошу принять мои документы
для участия в отборе номинантов.
Согласен на сбор и обработку
персональных данных.
Приложение: копия удостоверения личности
15 июня 2025 года""",)),
    Doc("h12", "heldout", "en", "II.2", 2024, 1, ("""ACADEMIC COUNCIL
Extract from the minutes No. 7
The Council approved the new course syllabus
"Secure Software Design" (5 ECTS)
developed by Madina Iskakova
for the 2024-2025 academic year
at the School of Cybersecurity
beginning in September 2024.""",)),
    Doc("h13", "heldout", "en", "I.7", 2023, 1, ("""CERTIFICATE OF COMPLETION
Arman Dzhaksybekov
has successfully completed the internship
"Curriculum Design for Engineering Educators"
Total workload: 80 academic hours
Vilnius, 2-20 July 2023
Issued on 15 January 2024""",)),
    Doc("h14", "heldout", "en", "I.5", 2025, 2, ("""STUDENT TECHNOLOGY WEEK
Final report of the jury
Number of teams: 34
Number of universities: 11""", """AWARD LETTER
Team "Steppe Robotics" won second place
in the national robotics competition for students.
Team supervisor: Dana Yermekova
Final round: 29 March 2025
Astana""")),
    Doc("h15", "heldout", "en", "III.2", 2022, 1, ("""LETTER OF APPRECIATION
The programme committee thanks
Viktor Pak
for his invited talk on assessment of
laboratory work given at the
Central Asian Education Summit
on 9 December 2022 in Tashkent.""",)),
    Doc("h16", "heldout", "en", "II.1", 2023, 1, ("""PUBLICATION NOTICE
The e-course "Discrete Mathematics"
prepared by Zarina Akhmet
includes 12 lectures and 6 quizzes.
It has been available on the learning portal
since February 2023.
Notice prepared: 10 June 2024""",)),
]
