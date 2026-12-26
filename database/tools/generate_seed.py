#!/usr/bin/env python3
"""Generates the large demo data set for GetTogether.

Usage (from the repository root):

    python database/tools/generate_seed.py

Appends a generated block to each hand-written seed script, after the line
`-- >>> GENERATED DEMO DATA (database/tools/generate_seed.py) >>>`:

  database/01_users.sql ... 07_notifications.sql   one block per module, loaded by Postgres in file order
  database/checks/seed_checks.sql                  consistency queries, every one must return 0 rows

Everything above the marker is hand-written and is never changed. Everything below it is replaced on every run,
so running the script twice gives the same files. The base data is read from the part above the marker only.

Seeded posts use bundled photos from backend/src/main/resources/demo-photos (see PHOTO_FILES).
The script only checks that they exist.

The generator is deterministic: it uses a fixed random seed, so the same SQL is produced on every run, and
every date in the SQL is relative to now(), so upcoming events stay upcoming and past events stay past.
It extends the hand-written base seeds (users 1-14, events 1-41, ...) and parses them to avoid collisions.
The Gradle task `generateDemoData` runs it before `bootRun` and `test`.
"""
import argparse
import json
import re
import unicodedata
from pathlib import Path

import random

SEED = 20260101
DATABASE_DIR = Path(__file__).resolve().parent.parent
DEFAULT_PHOTOS_DIR = DATABASE_DIR.parent / "backend" / "src" / "main" / "resources" / "demo-photos"

MARKER = "-- >>> GENERATED DEMO DATA (database/tools/generate_seed.py) >>>"
TIMEZONE_SQL = "SET timezone = 'Europe/Bucharest';\n"
SEED_FILES = {"users": "01_users.sql", "events": "02_events.sql", "participations": "03_participation.sql",
              "chat": "04_chat.sql", "posts": "05_posts.sql", "social": "06_social.sql",
              "notifications": "07_notifications.sql"}

DAY_START = "date_trunc('day', now())"
CATEGORIES = ["MUSIC", "SPORTS", "ART", "FOOD", "TECH", "NIGHTLIFE", "OUTDOORS", "EDUCATION", "OTHER"]

# Bundled Pexels photos, named demo-photo-<photographer>-<pexels id>.jpg.
PHOTO_FILES = [
    "demo-photo-biekir-litovchenko-30529409.jpg",
    "demo-photo-caleboquendo-3023317.jpg",
    "demo-photo-centre-for-ageing-better-40082862.jpg",
    "demo-photo-cristianojr9-27273074.jpg",
    "demo-photo-danikprihodko-15864911.jpg",
    "demo-photo-israwmx-17415163.jpg",
    "demo-photo-michael-brennan-14591832.jpg",
    "demo-photo-rdne-6519179.jpg",
    "demo-photo-rdne-7648472.jpg",
    "demo-photo-sebastian-contreras-36247303.jpg",
]
MAX_PHOTOS_PER_POST = 3
NEW_USER_COUNT = 46
BATCH_SIZE = 200

# Name, centre latitude, centre longitude, venues (name, latitude, longitude), new events, new users.
CITIES = {
    "Cluj-Napoca": (46.7712, 23.5897, 60, 8, [
        ("Form Space", 46.7742, 23.5788), ("Opera Nationala", 46.7697, 23.5937),
        ("Cluj Arena", 46.7687, 23.5720), ("BT Arena", 46.7656, 23.5700),
        ("Parcul Central", 46.7664, 23.5827), ("Casa Tranzit", 46.7730, 23.5846),
        ("Piata Unirii", 46.7693, 23.5899), ("Lacul Gheorgheni", 46.7595, 23.6069)]),
    "Bucharest": (44.4268, 26.1025, 55, 10, [
        ("Arenele Romane", 44.4086, 26.0966), ("Control Club", 44.4337, 26.0980),
        ("Ateneul Roman", 44.4413, 26.0972), ("Parcul Herastrau", 44.4710, 26.0820),
        ("Arena Nationala", 44.4372, 26.1525), ("Muzeul Taranului Roman", 44.4524, 26.0870),
        ("Piata Unirii", 44.4268, 26.1066), ("Gradina Cismigiu", 44.4357, 26.0911)]),
    "Timisoara": (45.7489, 21.2087, 30, 6, [
        ("Piata Victoriei", 45.7536, 21.2257), ("Parcul Rozelor", 45.7432, 21.2318),
        ("Opera Timisoara", 45.7549, 21.2252), ("Casa Artelor", 45.7556, 21.2268),
        ("Parcul Botanic", 45.7515, 21.2154), ("Stadionul Dan Paltinisanu", 45.7388, 21.2373),
        ("Bastionul Theresia", 45.7573, 21.2281)]),
    "Iasi": (47.1585, 27.6014, 30, 6, [
        ("Palatul Culturii", 47.1585, 27.5856), ("Teatrul National", 47.1624, 27.5855),
        ("Parcul Copou", 47.1787, 27.5655), ("Gradina Botanica", 47.1894, 27.5660),
        ("Piata Unirii", 47.1659, 27.5859), ("Iulius Mall", 47.1565, 27.6061),
        ("Casa Pogor", 47.1750, 27.5687)]),
    "Brasov": (45.6427, 25.5887, 25, 4, [
        ("Piata Sfatului", 45.6427, 25.5887), ("Tampa", 45.6381, 25.5961),
        ("Poiana Brasov", 45.5986, 25.5530), ("Cetatuia", 45.6470, 25.5990),
        ("Casa Muresenilor", 45.6416, 25.5880), ("Sala Sporturilor", 45.6567, 25.6100)]),
    "Sibiu": (45.7983, 24.1523, 22, 4, [
        ("Piata Mare", 45.7977, 24.1523), ("Muzeul Brukenthal", 45.7978, 24.1511),
        ("Muzeul Astra", 45.7619, 24.1359), ("Sala Transilvania", 45.7960, 24.1560),
        ("Parcul Sub Arini", 45.7958, 24.1445), ("Teatrul Gong", 45.7968, 24.1486)]),
    "Oradea": (47.0465, 21.9189, 20, 4, [
        ("Cetatea Oradea", 47.0580, 21.9330), ("Piata Unirii", 47.0535, 21.9200),
        ("Parcul Petofi", 47.0510, 21.9300), ("Filarmonica Oradea", 47.0568, 21.9332),
        ("Piata Ferdinand", 47.0545, 21.9340), ("Arena Antonio Alexe", 47.0469, 21.9087)]),
    "Constanta": (44.1598, 28.6348, 20, 4, [
        ("Cazinoul Constanta", 44.1727, 28.6616), ("Portul Tomis", 44.1690, 28.6600),
        ("Plaja Modern", 44.1840, 28.6575), ("Mamaia Beach Club", 44.2170, 28.6350),
        ("Parcul Tabacarie", 44.1900, 28.6600), ("Stadionul Farul", 44.1900, 28.6520)]),
}
CITY_AREA_LAT = 0.12
CITY_AREA_LON = 0.20
HOT_DAY_CITIES = ["Cluj-Napoca", "Bucharest", "Timisoara"]
HOT_DAYS = [3, 6]
EVENTS_PER_HOT_DAY = 5

# category -> (title, description) templates; descriptions carry words people search for.
EVENT_TEMPLATES = {
    "MUSIC": [
        ("Jazz Night", "Live jazz quartet playing standards and originals, with a late jam session."),
        ("Indie Rock Showcase", "Four emerging indie rock bands and a dj set. Doors open one hour before."),
        ("Acoustic Evening", "Singer-songwriters with guitars and stories, an intimate acoustic concert."),
        ("Electronic Sunset Session", "Deep house and melodic techno at golden hour with a great sound system."),
        ("Classical Gala", "An orchestra plays Romanian and European classics in a formal evening concert."),
        ("Open Air Folk Festival", "Traditional folk music, dancing and local food in one open air festival."),
        ("Hip Hop Cypher", "Local rappers, beatmakers and an open mic for newcomers."),
        ("Vinyl Listening Party", "Bring a record or just listen: rare vinyl played from start to finish."),
    ],
    "SPORTS": [
        ("City 10K Run", "A fast 10 km run through the city centre, timed, with a medal at the finish."),
        ("Five-a-side Football Cup", "A friendly football tournament, teams of five, trophies for the finalists."),
        ("Sunrise Yoga", "A relaxed yoga class for all levels, mats provided. Great way to start the day."),
        ("Basketball Pickup Game", "Casual basketball games, all levels welcome, just show up and play."),
        ("Cycling Tour", "A guided cycling tour of about 35 km at an easy pace with a coffee stop."),
        ("Tennis Open Day", "Free try-out courts and mini tournaments for beginners and club players."),
        ("Climbing Night", "Bouldering session with instructors, gear rental included."),
        ("Volleyball Beach Cup", "Two-on-two volleyball bracket, spectators and music included."),
    ],
    "ART": [
        ("Street Art Walk", "Guided walk through the best murals and graffiti of the neighbourhood."),
        ("Photography Exhibition", "Black and white city photography from twelve local photographers."),
        ("Pottery Workshop", "Shape your own clay bowl on the wheel and take it home after the firing."),
        ("Gallery Opening Night", "Opening of a contemporary painting exhibition with the artists present."),
        ("Life Drawing Session", "Relaxed drawing session with a live model, materials provided."),
        ("Sculpture Garden Tour", "Curator-led tour of an open air sculpture collection."),
        ("Illustration Fair", "Independent illustrators sell prints, zines and stickers."),
        ("Film Photography Lab", "Learn to develop black and white film in a real darkroom."),
    ],
    "FOOD": [
        ("Street Food Festival", "Forty food trucks, craft lemonade and live cooking shows all weekend."),
        ("Wine Tasting Evening", "Six Romanian wines paired with local cheese, guided by a sommelier."),
        ("Pasta Masterclass", "Learn to make fresh pasta and two sauces, then eat everything together."),
        ("Farmers Market Brunch", "Seasonal produce from local farmers and a communal brunch table."),
        ("Craft Beer Crawl", "Visit four craft breweries with a guide and tasting portions."),
        ("Vegan Cooking Night", "A hands-on plant-based cooking class and shared dinner."),
        ("Chocolate Workshop", "Make your own bonbons and bars with a master chocolatier."),
        ("Coffee Cupping", "Taste single origin coffees and learn how baristas judge them."),
    ],
    "TECH": [
        ("JavaScript Meetup", "Two talks about modern JavaScript and TypeScript, followed by networking."),
        ("Startup Pitch Night", "Eight early stage startups pitch to investors and the audience votes."),
        ("AI Workshop", "Hands-on machine learning workshop, bring your laptop. Python basics required."),
        ("Hackathon Weekend", "Build a prototype in 24 hours, with mentors, food and prizes."),
        ("Cloud Native Talks", "Practical talks on containers, Kubernetes and observability."),
        ("Game Dev Jam", "Make a small game in one evening, any engine, teams welcome."),
        ("Cybersecurity Basics", "Intro to web security for developers, with live hacking demos."),
        ("Data Science Lightning Talks", "Ten five-minute talks about data projects, from sports to cities."),
    ],
    "NIGHTLIFE": [
        ("Rooftop Party", "Cocktails, a dj and a skyline view, dress code smart casual."),
        ("Techno Night", "Hard techno until sunrise in a proper club with a big sound system."),
        ("Karaoke Battle", "Sing your favourite hits, the crowd picks the winner. Prizes for the best duet."),
        ("Retro Disco", "Seventies, eighties and nineties classics all night on the dance floor."),
        ("Student Welcome Party", "The biggest student party of the season with three rooms of music."),
        ("Latin Night", "Salsa and bachata with a free beginner lesson at the start."),
        ("Cocktail Masterclass", "Learn four classic cocktails from a bar champion, then drink them."),
        ("Pub Quiz Night", "Teams of up to six, five rounds, a keg for the winners."),
    ],
    "OUTDOORS": [
        ("Sunday Hike", "A moderate hike of about 12 km with panoramic views, bring water and good shoes."),
        ("Lake Picnic", "Blankets, games and homemade snacks by the lake, everyone brings something."),
        ("Sunrise Kayaking", "Paddle at sunrise with a guide, equipment and safety briefing included."),
        ("Tree Planting Day", "Plant trees with local volunteers, tools and gloves provided."),
        ("Stargazing Night", "Telescopes, hot tea and an astronomer explaining the autumn sky."),
        ("Trail Running Group", "A social trail run of 8 km, all paces, no one left behind."),
        ("Bird Watching Morning", "Early walk with an ornithologist, binoculars available to borrow."),
        ("Camping Weekend", "Two nights under the stars with a campfire, tents available."),
    ],
    "EDUCATION": [
        ("Language Exchange", "Practice English, German, Spanish and Romanian with native speakers."),
        ("Public Speaking Workshop", "Overcome stage fright with practical exercises and friendly feedback."),
        ("Financial Literacy Evening", "Budgeting, saving and investing basics explained without jargon."),
        ("Creative Writing Class", "Short story workshop with a published author, bring a notebook."),
        ("History Walking Lecture", "A lecture on the move through the old town and its secrets."),
        ("Career Day", "Meet recruiters, review your CV and attend short career talks."),
        ("Science Cafe", "A researcher explains a fresh discovery over coffee, questions encouraged."),
        ("Chess for Beginners", "Learn the rules and basic tactics, then play friendly games."),
    ],
    "OTHER": [
        ("Board Games Afternoon", "Hundreds of board games, volunteers to explain the rules, snacks included."),
        ("Book Swap", "Bring a book, take a book, talk about what you read."),
        ("Flea Market", "Vintage clothes, vinyl, furniture and handmade crafts from local sellers."),
        ("Charity Run for Animals", "A fun walk or run to support the local animal shelter."),
        ("Volunteer Cleanup Day", "Help clean the riverbank and the park, gloves and bags provided."),
        ("Comedy Open Mic", "Stand-up comedians try new material, sign up to perform on the night."),
        ("Pet Adoption Day", "Meet dogs and cats looking for a home, with vets giving free advice."),
        ("Community Garden Day", "Plant, water and weed in the shared garden, then share a lunch."),
    ],
}

START_HOURS = {
    "MUSIC": (19, 21), "SPORTS": (8, 19), "ART": (16, 19), "FOOD": (12, 19), "TECH": (17, 19),
    "NIGHTLIFE": (22, 23), "OUTDOORS": (8, 11), "EDUCATION": (10, 18), "OTHER": (11, 18),
}
DURATIONS = {
    "MUSIC": (2, 5), "SPORTS": (2, 4), "ART": (2, 4), "FOOD": (2, 8), "TECH": (2, 4),
    "NIGHTLIFE": (4, 6), "OUTDOORS": (3, 7), "EDUCATION": (2, 4), "OTHER": (2, 6),
}

FEMALE_NAMES = ["Andreea", "Maria", "Elena", "Ioana", "Cristina", "Raluca", "Bianca", "Alina", "Teodora", "Larisa",
                "Monica", "Roxana", "Simona", "Daria", "Oana", "Denisa", "Carina", "Miruna", "Ruxandra", "Paula",
                "Sorina", "Madalina", "Laura", "Georgiana", "Anca"]
MALE_NAMES = ["Andrei", "Mihai", "Alexandru", "Stefan", "Radu", "Bogdan", "Vlad", "Tudor", "Razvan", "Cosmin",
              "Dragos", "Sebastian", "Adrian", "Marius", "Catalin", "Florin", "Lucian", "Ovidiu", "Matei", "Darius",
              "Octavian", "Rares", "Silviu", "Viorel", "Nicolae"]
LAST_NAMES = ["Popescu", "Ionescu", "Dumitru", "Stoica", "Gheorghe", "Rusu", "Munteanu", "Matei", "Constantin",
              "Serban", "Marin", "Tudor", "Dinu", "Avram", "Barbu", "Lazar", "Toma", "Neagu", "Stan", "Pavel",
              "Moldovan", "Pop", "Muresan", "Cristea", "Oprea", "Vasile", "Radu", "Preda", "Nistor", "Cojocaru",
              "Lungu", "Anghel", "Ciobanu", "Diaconu", "Enache", "Florea", "Grigore", "Hanganu", "Iacob", "Luca"]
DIACRITICS = {"Stefan": "Ștefan", "Razvan": "Răzvan", "Catalin": "Cătălin", "Madalina": "Mădălina",
              "Rares": "Rareș", "Mihai": "Mihai", "Andreea": "Andreea", "Teodora": "Teodora", "Serban": "Șerban",
              "Muresan": "Mureșan", "Lazar": "Lazăr", "Constantin": "Constantin", "Georgiana": "Georgiana"}

POST_TEXTS = {
    5: ["Absolutely loved it, already waiting for the next one!", "Best event I went to this year.",
        "Great crowd, great vibe, perfect organisation.", "Worth every minute. Bring your friends next time!",
        "Amazing! The venue was perfect for this."],
    4: ["Really good, a few small things could be better but I would come again.",
        "Nice atmosphere and friendly people.", "Good event, a bit crowded at the start.",
        "Had a great time with the group.", "Solid evening, would recommend."],
    3: ["It was okay, nothing special.", "Decent event but the queue was long.",
        "Fun, although it started late.", "Average. The idea was better than the execution."],
    2: ["A bit disappointing, expected more.", "Too crowded and hard to hear anything."],
    1: ["Not for me, poorly organised."],
}
COMMENT_TEXTS = ["Looks amazing!", "Wish I had been there!", "Was there too, great night!", "Nice photos!",
                 "Totally agree, loved it.", "Which part was your favourite?", "See you at the next one!",
                 "The best one so far.", "Thanks for the tip, I will go next time.", "Haha same here!",
                 "Great review, convinced me to try the next edition.", "Ana, you were right about this one."]
CHAT_TEXTS = ["Hi everyone, who is coming?", "Can't wait for this!", "Is there parking nearby?",
              "I will be there ten minutes early.", "Anyone want to meet at the entrance?",
              "Bringing two friends along.", "What should I wear?", "The weather looks great for it.",
              "Just bought snacks for everyone.", "See you all there!", "Is it okay to bring a friend?",
              "Doors open one hour before, I checked.", "I will save a few seats.", "Great, see you soon!",
              "Does anyone have the exact meeting point?", "Looking forward to it."]
PERSONA_PREFERENCES = {
    1: ["MUSIC", "TECH", "FOOD"],
    15: ["NIGHTLIFE", "MUSIC"],
    16: ["SPORTS", "OUTDOORS"],
    17: ["OUTDOORS", "FOOD", "ART"],
    18: ["OTHER"],
}
ANA = 1
NIGHT_OWL = 15
SPORTS_FAN = 16
TRAVELER = 17
NEWBIE = 18
AFFINITY_PERSONAS = {NIGHT_OWL, SPORTS_FAN}
ANA_EXTRA_FRIENDS = 22
ANA_NEW_INCOMING_REQUESTS = 3
ANA_NEW_OUTGOING_REQUESTS = 3
ANA_UNRATED_RECENT_EVENTS = 3
LIVE_EVENT_CITIES = ["Cluj-Napoca", "Bucharest", "Timisoara", "Iasi"]


def quote(value):
    return "NULL" if value is None else "'" + str(value).replace("'", "''") + "'"


def interval(days, hours=0, minutes=0):
    return f"INTERVAL '{days} days {hours} hours {minutes} minutes'"


def day_expr(days, hours=0, minutes=0):
    return f"{DAY_START} + {interval(days, hours, minutes)}"


def ascii_fold(text):
    return unicodedata.normalize("NFKD", text).encode("ascii", "ignore").decode()


def batches(rows):
    for index in range(0, len(rows), BATCH_SIZE):
        yield rows[index:index + BATCH_SIZE]


def insert(table, columns, rows):
    out = []
    for chunk in batches(rows):
        out.append(f"INSERT INTO {table} ({', '.join(columns)})\nVALUES " + ",\n       ".join(chunk) + ";\n")
    return "\n".join(out)


def sync_sequence(table):
    return f"SELECT setval(pg_get_serial_sequence('{table}', 'id'), (SELECT max(id) FROM {table}));\n"


def weighted_sample(rng, weights, count):
    """Weighted sampling without replacement (Efraimidis-Spirakis); weights maps item -> weight."""
    keyed = sorted(((rng.random() ** (1.0 / weight), item) for item, weight in sorted(weights.items()) if weight > 0),
                   reverse=True)
    return [item for _, item in keyed[:count]]


def read_base(name):
    """The hand-written part of a seed script (everything above the marker) and the line ending it uses."""
    raw = (DATABASE_DIR / SEED_FILES[name]).read_text(encoding="utf-8", newline="")
    newline = "\r\n" if "\r\n" in raw else "\n"
    text = raw.replace("\r\n", "\n")
    if MARKER in text:
        text = text[:text.index(MARKER)]
    return text.rstrip("\n") + "\n", newline


class BaseSeed:
    """What the hand-written seed files already contain."""

    def __init__(self):
        users_sql = read_base("users")[0]
        self.password_hash = re.search(r"'(\$2[aby]\$[^']+)'", users_sql).group(1)
        self.users = re.findall(r"\('([^']+)',\s*'([^@']+@[^']+)',\s*'[^']*',\s*'([^']+)',", users_sql)
        events_sql = read_base("events")[0]
        self.event_count = len(re.findall(r"^\s+\('.*', INTERVAL '", events_sql, re.MULTILINE))
        # The hand-written scripts find their events by title, so a generated event must never reuse one of these.
        self.event_titles = {title.replace("''", "'")
                             for title in re.findall(r"^\s+\('((?:[^']|'')*)', '.*', INTERVAL '", events_sql, re.MULTILINE)}
        social_sql = read_base("social")[0]
        self.friendships = [(int(a), int(b), status)
                            for a, b, status in re.findall(r"\((\d+), (\d+), '(\w+)'\)", social_sql)]


def build_users(rng, base):
    users = {}
    for user_id, (name, email, city) in enumerate(base.users, start=1):
        users[user_id] = {"name": name, "email": email, "city": city, "created_days": -rng.randint(200, 330)}
    taken_names = {user["name"] for user in users.values()}
    taken_emails = {user["email"] for user in users.values()}

    home_cities = ["Cluj-Napoca"] * 4 + ["Brasov"]
    for city, spec in CITIES.items():
        home_cities += [city] * (spec[3] - (4 if city == "Cluj-Napoca" else 0) - (1 if city == "Brasov" else 0))
    home_cities = home_cities[:NEW_USER_COUNT]
    for city in home_cities:
        while True:
            first = rng.choice(FEMALE_NAMES + MALE_NAMES)
            last = rng.choice(LAST_NAMES)
            name = f"{DIACRITICS.get(first, first)} {DIACRITICS.get(last, last)}"
            email = f"{first}.{last}".lower() + "@gettogether.test"
            if name not in taken_names and email not in taken_emails:
                break
        taken_names.add(name)
        taken_emails.add(email)
        users[len(users) + 1] = {"name": name, "email": email, "city": city, "created_days": -rng.randint(10, 180)}
    users[NEWBIE]["created_days"] = -1
    for user in users.values():
        user["preferences"] = []
    for user_id, user in users.items():
        user["preferences"] = PERSONA_PREFERENCES.get(user_id) or rng.sample(CATEGORIES, rng.randint(1, 3))
        user["activity"] = 0.0 if user_id == NEWBIE else round(rng.uniform(0.4, 1.8), 2)
        user["post_factor"] = round(rng.uniform(0.3, 1.6), 2)
        user["rating_bias"] = rng.choice([-1, 0, 0, 0, 1, 1])
    users[ANA]["activity"] = 5.0
    users[TRAVELER]["activity"] = 3.0
    users[NIGHT_OWL]["activity"] = 2.5
    users[SPORTS_FAN]["activity"] = 2.5
    users[ANA]["post_factor"] = 2.5
    users[ANA]["rating_bias"] = 0
    return users


def users_sql(users, base):
    rows = []
    for user_id in range(len(base.users) + 1, len(users) + 1):
        user = users[user_id]
        rows.append("(" + ", ".join([
            str(user_id), quote(user["name"]), quote(user["email"]),
            quote(f"https://i.pravatar.cc/150?u={user['email']}"), quote(user["city"]), quote(base.password_hash),
            day_expr(user["created_days"], rng_hour(user_id))]) + ")")
    out = [insert("users", ["id", "display_name", "email", "avatar_url", "city", "password_hash", "created_at"], rows),
           sync_sequence("users")]
    preference_rows = [f"({user_id}, {quote(category)})" for user_id, user in sorted(users.items())
                       for category in user["preferences"]]
    out.append("INSERT INTO user_preferred_categories (user_id, category)\nVALUES "
               + ",\n       ".join(preference_rows) + "\nON CONFLICT DO NOTHING;\n")
    return "\n".join(out)


def rng_hour(salt):
    return 8 + (salt * 7) % 12


def build_events(rng, base, users):
    events = []
    first_id = base.event_count + 1
    users_by_city = {}
    for user_id, user in sorted(users.items()):
        users_by_city.setdefault(user["city"], []).append(user_id)
    title_counts = {}
    for city, spec in CITIES.items():
        count, venues = spec[2], spec[4]
        organizers = users_by_city[city]
        organizer_weights = {user_id: 1.0 / (index + 1) ** 0.8 for index, user_id in enumerate(organizers)}
        for index in range(count):
            category = CATEGORIES[index % len(CATEGORIES)] if index < len(CATEGORIES) * 2 else rng.choice(CATEGORIES)
            template_title, description = rng.choice(EVENT_TEMPLATES[category])
            # The app shows the city next to the title, so it stays out of the title. A repeat in one city gets a volume number.
            title = template_title
            key = (city, template_title)
            # A title the hand-written seed already uses counts as taken, so the first generated copy becomes "Vol. 2".
            title_counts[key] = title_counts.get(key, 1 if title in base.event_titles else 0) + 1
            if title_counts[key] > 1:
                title = f"{title} Vol. {title_counts[key]}"
            assert title not in base.event_titles, f"generated title {title!r} clashes with the hand-written seed"
            venue = rng.choice(venues)
            low, high = START_HOURS[category]
            events.append({
                "city": city, "category": category, "title": title, "description": description,
                "venue": venue, "hour": rng.randint(low, high), "minute": rng.choice([0, 0, 30]),
                "duration": rng.randint(*DURATIONS[category]),
                "organizer": weighted_sample(rng, organizer_weights, 1)[0],
                "state": "past" if rng.random() < 0.4 else "upcoming",
            })
    rng.shuffle(events)
    live_cities = list(LIVE_EVENT_CITIES)
    for event in events:
        if event["city"] in live_cities and event["state"] == "upcoming":
            event["state"] = "live"
            live_cities.remove(event["city"])
    hot_slots = {city: [(day, EVENTS_PER_HOT_DAY) for day in HOT_DAYS] for city in HOT_DAY_CITIES}
    for event in events:
        slots = hot_slots.get(event["city"])
        if slots and event["state"] == "upcoming" and slots[0][1] > 0:
            event["day"] = slots[0][0]
            slots[0] = (slots[0][0], slots[0][1] - 1)
            if slots[0][1] == 0:
                slots.pop(0)
            if not slots:
                del hot_slots[event["city"]]
        elif event["state"] == "past":
            event["day"] = -rng.randint(2, 170)
        elif event["state"] == "upcoming":
            event["day"] = rng.randint(0, 70)
        else:
            event["day"] = 0
    for offset, event in enumerate(events):
        event["id"] = first_id + offset
        event["end_day"] = event["day"] + (event["hour"] + event["duration"]) // 24
        lead = rng.randint(3, 60)
        event["created_day"] = min(event["day"] - lead, -2)
        event["created_hour"] = rng.randint(8, 20)
    return events


def event_start_expr(event):
    if event["state"] == "live":
        return "now() - INTERVAL '1 hour 30 minutes'"
    return day_expr(event["day"], event["hour"], event["minute"])


def event_end_expr(event):
    if event["state"] == "live":
        return "now() + INTERVAL '2 hours 30 minutes'"
    return f"{event_start_expr(event)} + INTERVAL '{event['duration']} hours'"


def event_ended(event):
    return event["state"] == "past"


def build_participations(rng, users, events):
    users_by_city = {}
    for user_id, user in sorted(users.items()):
        users_by_city.setdefault(user["city"], []).append(user_id)
    clusters = []
    for city, city_users in users_by_city.items():
        members = [u for u in city_users if u != NEWBIE]
        rng.shuffle(members)
        size = 5
        for index in range(0, len(members), size):
            group = members[index:index + size]
            if len(group) >= 3:
                clusters.append((city, group))
    clusters_by_city = {}
    for city, group in clusters:
        clusters_by_city.setdefault(city, []).append(group)

    forced = {}
    for city in CITIES:
        city_events = [e for e in events if e["city"] == city]
        for state, take in (("past", 3), ("upcoming", 2)):
            for event in [e for e in city_events if e["state"] == state][:take]:
                forced.setdefault(event["id"], []).append(TRAVELER)

    going = {}
    interested = {}
    joined_day = {}
    for event in sorted(events, key=lambda e: e["id"]):
        eligible = {uid: user for uid, user in users.items()
                    if user["activity"] > 0 and user["created_days"] < event["day"] - 1}
        target = max(2, min(30, int(rng.lognormvariate(1.9, 0.55))))
        chosen = []
        for user_id in forced.get(event["id"], []):
            if user_id in eligible:
                chosen.append(user_id)
        if rng.random() < 0.45 and clusters_by_city.get(event["city"]):
            for user_id in rng.choice(clusters_by_city[event["city"]]):
                if user_id in eligible and user_id not in chosen and rng.random() < 0.8:
                    chosen.append(user_id)
        weights = {}
        for user_id, user in eligible.items():
            if user_id in chosen:
                continue
            city_factor = 3.0 if user["city"] == event["city"] else (1.2 if user_id == TRAVELER else 0.15)
            preference_factor = 4.0 if event["category"] in user["preferences"] else 1.0
            weights[user_id] = user["activity"] * city_factor * preference_factor
        chosen += weighted_sample(rng, weights, max(0, target - len(chosen)))
        going[event["id"]] = chosen
        rest = {uid: (3.0 if event["category"] not in eligible[uid]["preferences"] else 0.5) * eligible[uid]["activity"]
                for uid in eligible if uid not in chosen and uid != ANA}
        interested[event["id"]] = weighted_sample(rng, rest, int(len(chosen) * 0.4))
        latest = min(event["day"] - 1, -1)
        for user_id in chosen + interested[event["id"]]:
            earliest = max(event["created_day"], users[user_id]["created_days"] + 1)
            lowest = min(earliest, latest)
            joined_day[(user_id, event["id"])] = rng.randint(lowest, latest)
    return going, interested, joined_day, clusters


def assign_capacity(rng, events, going):
    for event in events:
        count = len(going[event["id"]])
        roll = rng.random()
        if roll < 0.12:
            event["capacity"] = None
        elif roll < 0.30 and count >= 3:
            event["capacity"] = count
        else:
            event["capacity"] = count + rng.choice([3, 5, 10, 20, 50, 100, 300, 800, 2000])


def events_sql(events):
    rows = []
    for event in sorted(events, key=lambda e: e["id"]):
        venue_name, latitude, longitude = event["venue"]
        rows.append("(" + ", ".join([
            str(event["id"]), quote(event["title"]), quote(event["description"]), quote(event["category"]),
            event_start_expr(event), event_end_expr(event), quote(event["city"]), quote(venue_name),
            str(latitude), str(longitude), quote(f"https://picsum.photos/seed/gt-event-{event['id']}/800/450"),
            "NULL" if event["capacity"] is None else str(event["capacity"]), str(event["organizer"]),
            day_expr(event["created_day"], event["created_hour"])]) + ")")
    return "\n".join([
        insert("events", ["id", "title", "description", "category", "starts_at", "ends_at", "city", "location_name",
                          "latitude", "longitude", "image_url", "capacity", "organizer_id", "created_at"], rows),
        sync_sequence("events")])


def participations_sql(events_by_id, going, interested, joined_day):
    rows = []
    for event_id in sorted(going):
        for status, user_ids in (("GOING", going[event_id]), ("NOT_INTERESTED", interested[event_id])):
            for user_id in user_ids:
                rows.append(f"({event_id}, {user_id}, '{status}', "
                            f"{day_expr(joined_day[(user_id, event_id)], rng_hour(user_id + event_id))})")
    return insert("participations", ["event_id", "user_id", "status", "created_at"], rows), len(rows)


def build_friendships(rng, base, users, clusters):
    pairs = {}
    for requester, addressee, _ in base.friendships:
        pairs[(min(requester, addressee), max(requester, addressee))] = None
    rows = []

    def add(requester, addressee, status):
        key = (min(requester, addressee), max(requester, addressee))
        if key in pairs or requester == addressee or NEWBIE in key:
            return False
        if ANA in key and (set(key) & {7, 8} or (key[0] == ANA and key[1] <= len(base.users))):
            return False
        pairs[key] = len(rows)
        rows.append({"requester": requester, "addressee": addressee, "status": status,
                     "days": -rng.randint(2, 200)})
        return True

    for _, group in clusters:
        for index, first in enumerate(group):
            for second in group[index + 1:]:
                if first != ANA and second != ANA:
                    add(first, second, "ACCEPTED")
    ids = [uid for uid in sorted(users) if uid != NEWBIE]
    for user_id in ids:
        same_city = [u for u in ids if users[u]["city"] == users[user_id]["city"] and u != user_id]
        for _ in range(rng.randint(5, 10)):
            pool = same_city if same_city and rng.random() < 0.7 else ids
            other = rng.choice(pool)
            if user_id != ANA and other != ANA:
                add(user_id, other, "ACCEPTED")
    new_users = [uid for uid in ids if uid > len(base.users)]
    ana_friends = weighted_sample(
        rng, {u: 4.0 if users[u]["city"] == users[ANA]["city"] else 1.0 for u in new_users}, ANA_EXTRA_FRIENDS)
    for user_id in ana_friends:
        add(ANA, user_id, "ACCEPTED") if rng.random() < 0.5 else add(user_id, ANA, "ACCEPTED")
    others = [u for u in new_users if (ANA, u) not in pairs and (u, ANA) not in pairs]
    rng.shuffle(others)
    incoming = others[:ANA_NEW_INCOMING_REQUESTS]
    outgoing = others[ANA_NEW_INCOMING_REQUESTS:ANA_NEW_INCOMING_REQUESTS + ANA_NEW_OUTGOING_REQUESTS]
    for user_id in incoming:
        add(user_id, ANA, "PENDING")
    for user_id in outgoing:
        add(ANA, user_id, "PENDING")
    for _ in range(30):
        first, second = rng.sample(ids, 2)
        if ANA not in (first, second):
            add(first, second, "PENDING")
    first_id = len(base.friendships) + 1
    for offset, row in enumerate(rows):
        row["id"] = first_id + offset
    return rows


def friendships_sql(rows):
    values = [f"({r['id']}, {r['requester']}, {r['addressee']}, '{r['status']}', "
              f"{day_expr(r['days'], rng_hour(r['id']))})" for r in rows]
    return "\n".join([insert("friendships", ["id", "requester_id", "addressee_id", "status", "created_at"], values),
                      sync_sequence("friendships")])


def build_posts(rng, users, events, going, joined_day):
    ended = sorted((e for e in events if event_ended(e)), key=lambda e: e["day"], reverse=True)
    unrated = []
    for event in ended:
        if ANA in going[event["id"]] and len(unrated) < ANA_UNRATED_RECENT_EVENTS:
            unrated.append(event["id"])
    quality = {e["id"]: rng.choice([-1, 0, 0, 1, 1]) for e in ended}
    posts = []
    for event in ended:
        for user_id in going[event["id"]]:
            if user_id == ANA and event["id"] in unrated:
                continue
            fan = user_id in AFFINITY_PERSONAS and event["category"] in users[user_id]["preferences"]
            if rng.random() >= (1.0 if fan else min(0.9, 0.28 * users[user_id]["post_factor"])):
                continue
            rating = max(1, min(5, 4 + users[user_id]["rating_bias"] + quality[event["id"]] + rng.choice([-1, 0, 0, 1])))
            if user_id in AFFINITY_PERSONAS:
                # Fans of a category love it and are harder on everything else, which shows in their stats.
                rating = 5 if fan else min(rating, 3)
            post = {"id": len(posts) + 1, "user": user_id, "event": event["id"], "rating": rating,
                    "text": rng.choice(POST_TEXTS[rating]) if rng.random() < 0.85 else None,
                    "delay_hours": rng.randint(2, 72), "photos": [], "comments": []}
            if rng.random() < 0.35:
                post["photos"] = rng.sample(PHOTO_FILES, rng.randint(1, MAX_PHOTOS_PER_POST))
            posts.append(post)
    posts_by_event = {}
    for post in posts:
        posts_by_event.setdefault(post["event"], []).append(post)
    for event_id, event_posts in posts_by_event.items():
        popular = len(going[event_id]) >= 10 or len(event_posts) >= 3
        if not popular:
            continue
        for post in event_posts:
            if rng.random() < 0.6:
                commenters = [u for u in going[event_id] if u != post["user"]]
                for commenter in rng.sample(commenters, min(len(commenters), rng.randint(1, 3))):
                    post["comments"].append({"user": commenter, "text": rng.choice(COMMENT_TEXTS),
                                             "delay_hours": post["delay_hours"] + rng.randint(1, 96)})
    return posts, unrated


def posts_sql(posts, events_by_id):
    post_rows, photo_rows, comment_rows = [], [], []
    comment_id = 0
    for post in posts:
        end = event_end_expr(events_by_id[post["event"]])
        post_rows.append(f"({post['id']}, {post['user']}, {post['event']}, {post['rating']}, {quote(post['text'])}, "
                         f"LEAST(now() - INTERVAL '5 minutes', {end} + INTERVAL '{post['delay_hours']} hours'))")
        for position, photo in enumerate(post["photos"]):
            photo_rows.append(f"({post['id']}, {quote(photo)}, {position})")
        for comment in post["comments"]:
            comment_id += 1
            comment_rows.append(f"({post['id']}, {comment['user']}, {quote(comment['text'])}, "
                                f"LEAST(now() - INTERVAL '1 minute', {end} + INTERVAL '{comment['delay_hours']} hours'))")
    return "\n".join([
        insert("posts", ["id", "user_id", "event_id", "rating", "text", "created_at"], post_rows),
        sync_sequence("posts"),
        insert("post_photos", ["post_id", "file_name", "position"], photo_rows),
        insert("post_comments", ["post_id", "user_id", "text", "created_at"], comment_rows)]), len(comment_rows)


def chat_sql(rng, events, going, joined_day):
    rows = []
    candidates = [e for e in events if len(going[e["id"]]) >= 4 and e["state"] != "live"]
    for event in rng.sample(candidates, min(len(candidates), 90)):
        members = going[event["id"]]
        messages = []
        for _ in range(rng.randint(4, 12)):
            user_id = rng.choice(members)
            latest = min(event["day"] - 1, -1)
            earliest = min(joined_day[(user_id, event["id"])], latest)
            messages.append((rng.randint(earliest, latest), rng.randint(8, 22), rng.randint(0, 59), user_id))
        for day, hour, minute, user_id in sorted(messages):
            rows.append(f"({event['id']}, {user_id}, {quote(rng.choice(CHAT_TEXTS))}, {day_expr(day, hour, minute)})")
    return insert("chat_messages", ["event_id", "user_id", "content", "sent_at"], rows), len(rows)


def notifications_sql(rng, users, events, going, posts, unrated, friendships, base):
    rows = []
    events_by_id = {e["id"]: e for e in events}

    def row(kind, payload, created, read_after_hours):
        read = "NULL" if read_after_hours is None else f"LEAST(now(), {created} + INTERVAL '{read_after_hours} hours')"
        rows.append(f"({ANA}, '{kind}', {quote(json.dumps(payload))}::jsonb, {created}, {read})")

    new_events = [e for e in events if e["state"] == "upcoming" and e["city"] == users[ANA]["city"]
                  and e["category"] in users[ANA]["preferences"]][:8]
    for index, event in enumerate(new_events):
        row("NEW_EVENT", {"eventId": event["id"], "eventTitle": event["title"], "category": event["category"]},
            day_expr(event["created_day"], event["created_hour"], 5), 6 if index % 2 == 0 else None)
    for index, event_id in enumerate(unrated):
        event = events_by_id[event_id]
        row("RATE_EVENT", {"eventId": event_id, "eventTitle": event["title"]},
            f"LEAST(now() - INTERVAL '1 minute', {event_end_expr(event)} + INTERVAL '1 hours')",
            None if index < 2 else 3)
    pending = [(i + 1, a, b) for i, (a, b, s) in enumerate(base.friendships) if s == "PENDING" and b == ANA]
    pending += [(f["id"], f["requester"], f["addressee"]) for f in friendships
                if f["status"] == "PENDING" and f["addressee"] == ANA]
    for index, (request_id, requester, addressee) in enumerate(pending):
        row("FRIEND_REQUEST", {"requestId": request_id, "requesterId": requester,
                               "requesterName": users[requester]["name"], "addresseeId": addressee},
            day_expr(-(index + 1), 10 + index), None if index == 0 else 2)
    return insert("notifications", ["user_id", "type", "payload", "created_at", "read_at"], rows)


def base_event_timestamps_sql(base):
    """The base seed stamps events with now(); move them before the event starts."""
    return f"""UPDATE events
SET created_at = LEAST(starts_at - INTERVAL '14 days', now() - INTERVAL '1 day')
WHERE id <= {base.event_count};
"""


def base_participation_timestamps_sql(base):
    """The base seed stamps participations with now(); move them after the event was published."""
    return f"""UPDATE participations p
SET created_at = e.created_at + INTERVAL '1 day'
FROM events e
WHERE e.id = p.event_id
  AND e.id <= {base.event_count};
"""


def check_photos(photos_dir):
    missing = [name for name in PHOTO_FILES if not (photos_dir / name).is_file()]
    if missing:
        raise SystemExit(f"Missing demo photos in {photos_dir}: {', '.join(missing)}")


def checks_sql():
    area_rows = ",\n         ".join(
        f"({quote(city)}, {spec[0] - CITY_AREA_LAT}, {spec[0] + CITY_AREA_LAT}, "
        f"{spec[1] - CITY_AREA_LON}, {spec[1] + CITY_AREA_LON})" for city, spec in CITIES.items())
    return f"""-- Consistency checks for the demo data. Every query must return zero rows; any row it returns is a bug in the seed.
-- Run against a freshly created database:
--   docker compose exec -T db psql -U gettogether -d gettogether -f - < database/checks/seed_checks.sql
-- Generated by database/tools/generate_seed.py, do not edit by hand.

-- Events with more people GOING than their capacity.
SELECT e.id, e.title, e.capacity, count(*) AS going
FROM events e
         JOIN participations p ON p.event_id = e.id AND p.status = 'GOING'
WHERE e.capacity IS NOT NULL
GROUP BY e.id, e.title, e.capacity
HAVING count(*) > e.capacity;

-- Posts written by someone who was not GOING, or about an event that has not ended.
SELECT po.id, po.user_id, po.event_id
FROM posts po
         JOIN events e ON e.id = po.event_id
         LEFT JOIN participations p ON p.event_id = po.event_id AND p.user_id = po.user_id AND p.status = 'GOING'
WHERE p.id IS NULL
   OR e.ends_at >= now();

-- Chat messages from users who are not GOING to the event.
SELECT m.id, m.user_id, m.event_id
FROM chat_messages m
         LEFT JOIN participations p ON p.event_id = m.event_id AND p.user_id = m.user_id AND p.status = 'GOING'
WHERE p.id IS NULL;

-- Friendships with oneself, and pairs stored twice (A-B and B-A).
SELECT id, requester_id, addressee_id
FROM friendships
WHERE requester_id = addressee_id;
SELECT LEAST(requester_id, addressee_id) AS first_user, GREATEST(requester_id, addressee_id) AS second_user, count(*)
FROM friendships
GROUP BY 1, 2
HAVING count(*) > 1;

-- Events that end before they start, or that were created after they started.
SELECT id, title, starts_at, ends_at, created_at
FROM events
WHERE ends_at <= starts_at
   OR created_at > starts_at;

-- Participations created after the event started.
SELECT p.id, p.user_id, p.event_id
FROM participations p
         JOIN events e ON e.id = p.event_id
WHERE p.created_at > e.starts_at;

-- Events located outside the area of their city.
SELECT e.id, e.title, e.city, e.latitude, e.longitude
FROM events e
         LEFT JOIN (VALUES {area_rows}) AS area(city, min_latitude, max_latitude, min_longitude, max_longitude)
                   ON area.city = e.city
WHERE e.latitude IS NULL
   OR e.longitude IS NULL
   OR area.city IS NULL
   OR e.latitude NOT BETWEEN area.min_latitude AND area.max_latitude
   OR e.longitude NOT BETWEEN area.min_longitude AND area.max_longitude;

-- Photos, comments and notifications that point at rows that do not exist.
SELECT ph.id FROM post_photos ph LEFT JOIN posts po ON po.id = ph.post_id WHERE po.id IS NULL;
SELECT c.id FROM post_comments c LEFT JOIN posts po ON po.id = c.post_id WHERE po.id IS NULL;
SELECT n.id
FROM notifications n
         LEFT JOIN friendships f ON f.id = (n.payload ->> 'requestId')::bigint AND f.status = 'PENDING'
WHERE n.type = 'FRIEND_REQUEST'
  AND f.id IS NULL;
"""


GOING_COUNTS_SQL = """UPDATE events
SET going_count = going.total
FROM (SELECT event_id, count(*) AS total FROM participations WHERE status = 'GOING' GROUP BY event_id) going
WHERE events.id = going.event_id;"""


def write_seed_scripts(sections):
    """Replace the generated block at the end of each seed script; the hand-written part stays byte for byte."""
    for name, parts in sections.items():
        base, newline = read_base(name)
        block = MARKER + "\n" + TIMEZONE_SQL + "\n" + "\n".join(f"-- {title}\n{sql}" for title, sql in parts)
        text = base + "\n" + block
        (DATABASE_DIR / SEED_FILES[name]).write_text(text.replace("\n", newline), encoding="utf-8", newline="")


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--checks-output", type=Path, default=DATABASE_DIR / "checks" / "seed_checks.sql")
    parser.add_argument("--photos-dir", type=Path, default=DEFAULT_PHOTOS_DIR)
    args = parser.parse_args()
    check_photos(args.photos_dir)

    rng = random.Random(SEED)
    base = BaseSeed()
    users = build_users(rng, base)
    events = build_events(rng, base, users)
    events_by_id = {e["id"]: e for e in events}
    going, interested, joined_day, clusters = build_participations(rng, users, events)
    assign_capacity(rng, events, going)
    friendships = build_friendships(rng, base, users, clusters)
    posts, unrated = build_posts(rng, users, events, going, joined_day)

    participations, participation_count = participations_sql(events_by_id, going, interested, joined_day)
    post_part, comment_count = posts_sql(posts, events_by_id)
    chat_part, chat_count = chat_sql(rng, events, going, joined_day)
    sections = {
        "users": [("Users, avatars and preferred categories", users_sql(users, base))],
        "events": [("Base seed: events must be published before they start", base_event_timestamps_sql(base)),
                   ("Events across eight cities", events_sql(events))],
        "participations": [("Base seed: participations must come after the event was published",
                            base_participation_timestamps_sql(base)),
                           ("Participations (GOING and NOT_INTERESTED), never above capacity", participations),
                           ("Going counts of the events (kept in sync by the events module afterwards)",
                            GOING_COUNTS_SQL)],
        "chat": [("Chat messages, only from GOING users", chat_part)],
        "posts": [("Posts, photos and comments, only from GOING users of ended events", post_part)],
        "social": [("Friendships and friend requests", friendships_sql(friendships))],
        "notifications": [("Notifications for user 1",
                           notifications_sql(rng, users, events, going, posts, unrated, friendships, base))],
    }
    write_seed_scripts(sections)
    args.checks_output.parent.mkdir(parents=True, exist_ok=True)
    args.checks_output.write_text(checks_sql(), encoding="utf-8", newline="\n")

    going_total = sum(len(v) for v in going.values())
    print(f"users: {len(users)}, new events: {len(events)} in {len(CITIES)} cities, participation rows: "
          f"{participation_count} ({going_total} going), friendships: {len(friendships) + len(base.friendships)}, "
          f"posts: {len(posts)}, comments: {comment_count}, chat messages: {chat_count}")


if __name__ == "__main__":
    main()
