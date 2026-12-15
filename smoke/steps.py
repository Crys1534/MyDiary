#!/usr/bin/env python3
import os, sys, subprocess
sys.path.insert(0, os.path.dirname(__file__))
from ui import *

os.makedirs(OUT, exist_ok=True)


def show(label, full=False):
    """Screenshot + list of the visible things (text / id), to read without looking at the picture."""
    fn = snap(label)
    xml = dump(fn)
    log("-- %s" % fn)
    for n in nodes(xml):
        if n["rid"].startswith("com.android.systemui") or n["rid"].endswith("navigationBarBackground"):
            continue
        if not full and not (n["text"] or n["desc"]):
            continue
        log("   [%s] text=%r desc=%r %s click=%s @%d,%d" % (n["rid"].split("/")[-1], n["text"][:60], n["desc"][:40], n["cls"].split(".")[-1], n["clickable"], n["cx"], n["cy"]))


def node_ids():
    return set(n["rid"].split("/")[-1] for n in nodes())


def node_text(rid):
    n = find(rid=rid)
    return n["text"] if n else None


def keyboard_shown():
    out = adb("shell", "dumpsys", "input_method")
    return "mInputShown=true" in out


def close_keyboard():
    """Presses BACK only while the keyboard is open (a BACK without keyboard would leave the diary)."""
    for _ in range(3):
        if not keyboard_shown():
            return True
        key(4)
        sleep(0.7)
    return not keyboard_shown()


def dismiss_intro():
    """Closes the first-run dialogs (compat warning, release note, showcase 'Next')."""
    for _ in range(10):
        if tap(rid="android:id/button1"):
            continue
        n = find(text="Ok", contains=False)
        if n:
            tap_xy(n["cx"], n["cy"])
            continue
        n = find(text="Next", contains=False)
        if n:
            tap_xy(n["cx"], n["cy"])
            continue
        break


def step(name, fn):
    # smoke/only.txt (optional): only the steps whose name has one of the words in it are run
    only_file = os.path.join(os.path.dirname(os.path.abspath(__file__)), "only.txt")
    if os.path.exists(only_file):
        words = [w.strip() for w in open(only_file).read().split(",") if w.strip()]
        if words and not any(w in name for w in words):
            log("== (skipped) " + name)
            return
    log("== " + name)
    try:
        fn()
    except Exception as e:  # keep going: the next steps may still work
        log("   STEP FAILED: %r" % (e,))


def launch():
    adb("shell", "am", "start", "-n", PKG + "/com.kiminonawa.mydiary.init.InitActivity")
    sleep(10)
    show("launch")
    dismiss_intro()
    sleep(1)
    show("main")


def restart(label=None):
    adb("shell", "am", "force-stop", PKG)
    adb("shell", "am", "start", "-n", PKG + "/com.kiminonawa.mydiary.init.InitActivity")
    sleep(7)
    if label:
        show(label, full=True)   # before the intro dialogs are closed
    dismiss_intro()
    sleep(1)


def alive(label):
    pid = adb("shell", "pidof", PKG).strip()
    log("   APP %s after '%s'" % ("ALIVE (pid %s)" % pid if pid else "IS DEAD", label))
    return bool(pid)


def search_test():
    """Typing in the search box of the main page must not close the app."""
    restart()
    if not tap(rid="EDT_main_topic_search"):
        show("no_search_box", full=True)
        return
    type_text("a")
    sleep(2)
    show("search_a", full=True)
    alive("search a")
    type_text("bc")
    sleep(2)
    show("search_abc")
    alive("search abc")
    for _ in range(3):
        key(67)  # delete
    sleep(2)
    show("search_cleared")
    alive("search cleared")


def drag_test():
    """Long press + drag a topic to another place."""
    restart()
    topics = [n for n in nodes() if n["rid"].endswith("TV_topic_title")]
    log("   topics found: %s" % [t["text"] for t in topics])
    if len(topics) < 3:
        show("no_topics", full=True)
        return
    a, b = topics[0], topics[2]
    show("before_drag")
    adb("shell", "input", "draganddrop", str(a["cx"]), str(a["cy"]), str(b["cx"]), str(b["cy"] + 40), "1500")
    sleep(3)
    show("after_drag", full=True)
    alive("drag")


def write_entry():
    tap(text="DIARY")
    sleep(3)
    dismiss_intro()
    tap(rid="But_diary_topbar_diary")
    sleep(2)
    show("new_diary", full=True)
    # title
    tap(rid="EDT_diary_title")
    type_text("Prueba negrita")
    # tags: only with the pencil of the cover (the old tags box is hidden now)
    log("   tags box visible (must be False): %s" % ("EDT_diary_tags" in node_ids()))
    if tap(rid="IV_diary_cover_tag_add"):
        sleep(2)
        show("new_entry_tags_dialog", full=True)
        type_text("escuela viaje")
        tap(rid="android:id/button1")
        sleep(1)
    else:
        log("   NO PENCIL IN THE NEW ENTRY")
    close_keyboard()
    show("title_tags_typed")
    # first text box
    tap(rid="LL_diary_item_content")
    sleep(1)
    type_text("hola mundo bonito")
    show("text_typed", full=True)
    report_edit_bar("with keyboard")
    # long press on the first word to select it, close the keyboard (the word must stay marked),
    # then bold + italic with the buttons
    n = find(text="hola mundo bonito")
    if n:
        x = n["b"][0] + 70
        adb("shell", "input", "swipe", str(x), str(n["cy"]), str(x), str(n["cy"]), "900")
        sleep(1)
        show("word_selected")
        # the keyboard covers the edit bar: close it (the word must stay marked)
        log("   keyboard closed: %s" % close_keyboard())
        sleep(1)
        show("word_selected_keyboard_closed")
        tap(rid="IV_diary_bold")
        sleep(1)
        show("bold_done")
        tap(rid="IV_diary_italic")
        sleep(1)
        show("italic_done")
    list_test()
    # checklist (keyboard closed first, the edit bar is under it)
    close_keyboard()
    sleep(1)
    plus("Checklist")
    sleep(1)
    type_text("comprar pan")
    key(66)  # enter -> next line
    type_text("llamar a mama")
    show("checklist_typed", full=True)
    close_keyboard()
    sleep(1)
    show("keyboard_closed", full=True)
    photos_test()
    audio_test()
    location_test()
    tap(rid="IV_diary_save")
    sleep(3)
    show("after_save")
    db_check()


def list_menu(item):
    """The list button of the edit bar opens a small menu: tap one of its items."""
    close_keyboard()
    if not tap(rid="IV_diary_list"):
        log("   NO LIST BUTTON")
        show("no_list_button", full=True)
        return False
    sleep(1)
    n = find(text=item, contains=False)
    if not n:
        log("   menu item not found: %s" % item)
        show("list_menu_missing", full=True)
        return False
    tap_xy(n["cx"], n["cy"])
    sleep(1)
    return True


def list_test():
    """Bullets, numbered list and quote: Enter continues the list, Enter on an empty line ends it."""
    n = find(text="hola mundo bonito")
    if not n:
        log("   list test: text box not found")
        return
    tap_xy(n["b"][2] - 30, n["cy"])  # the end of the text
    sleep(1)
    key(66)
    if list_menu("Bullets"):
        show("list_bullets_menu_done", full=True)
        type_text("uno")
        key(66)
        type_text("dos")
        key(66)
        key(66)  # empty bullet + Enter -> the list ends
        type_text("sin lista")
        key(66)
    if list_menu("Numbered list"):
        type_text("primero")
        key(66)
        type_text("segundo")
        key(66)
        type_text("tercero")
        key(66)
        key(66)
        type_text("fin numeros")
        key(66)
    if list_menu("Quote"):
        type_text("una cita de prueba bastante larga para que se rompa en varias lineas y se vea el margen")
    sleep(1)
    show("lists_typed", full=True)
    close_keyboard()
    sleep(1)
    show("lists_keyboard_closed")
    alive("lists")


def make_png(path, w, h, base):
    """A plain picture with a big colored frame and stripes, to see how it is cut (no extra libraries)."""
    import zlib, struct
    raw = bytearray()
    for y in range(h):
        raw.append(0)
        for x in range(w):
            if x < 30 or y < 30 or x >= w - 30 or y >= h - 30:
                raw.extend(b"\x00\x00\x00")  # black frame: if it is cut, the frame disappears
            else:
                stripe = (x * 6 // w)
                r, g, b = base
                raw.extend(bytes([(r + stripe * 30) % 256, (g + (y * 255 // h)) % 256, (b + stripe * 10) % 256]))

    def chunk(t, d):
        c = struct.pack(">I", len(d)) + t + d
        return c + struct.pack(">I", zlib.crc32(t + d) & 0xffffffff)
    png = (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 2, 0, 0, 0))
           + chunk(b"IDAT", zlib.compress(bytes(raw), 6)) + chunk(b"IEND", b""))
    with open(path, "wb") as f:
        f.write(png)


AUDIO_LINKS = [
    ("mp3", "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-1.mp3"),
    # a real m4a with the index (moov) at the END of the file, like the recorders make them
    ("m4a", "https://raw.githubusercontent.com/Crys1534/MyDiary/master/smoke/test-audio.m4a"),
    # not an audio: a web page (like Google Drive when the file is not shared) -> a clear error
    ("page", "https://example.com/"),
]


def audio_times():
    return [n["text"] for n in nodes() if n["rid"].endswith("TV_diary_audio_time")]


def audio_messages():
    """Toasts / texts of the audio errors that are on the screen right now."""
    words = ("could not", "link gave", "did not let", "too big", "format")
    return [n["text"][:90] for n in nodes() if n["text"] and any(w in n["text"] for w in words)]


def add_audio(url, tag):
    close_keyboard()
    sleep(1)
    if not plus("Audio"):
        show("no_audio_button_%s" % tag, full=True)
        return False
    sleep(2)
    show("audio_dialog_%s" % tag, full=True)
    type_text(url)
    tap(rid="android:id/button1")
    sleep(2)
    show("audio_added_%s" % tag, full=True)
    return True


def play_audios(tag, wait):
    """Presses play on the NEWEST audio (the lowest one: new audios are added at the end of the entry),
    waits, and prints what it says every 2 seconds (download percentage, time, errors)."""
    # go to the bottom of the entry, where the new audio is (and let the scroll stop before touching)
    for _ in range(4):
        adb("shell", "input", "swipe", "540", "1700", "540", "700", "300")
        sleep(1)
    sleep(2)
    plays = [n for n in nodes() if n["rid"].endswith("IV_diary_audio_play") and n["cy"] < 2180]
    log("   audios on the screen: %d, before: %s" % (len(plays), audio_times()))
    if not plays:
        show("audio_no_play_%s" % tag, full=True)
        return
    n = max(plays, key=lambda p: p["cy"])
    log("   tapping the lowest play button @%d,%d" % (n["cx"], n["cy"]))
    tap_xy(n["cx"], n["cy"])
    waited = 0
    while waited < wait:
        sleep(2)
        waited += 2
        log("   t+%ds (%s): %s %s" % (waited, tag, audio_times(), audio_messages()))
    show("audio_playing_%s" % tag, full=True)
    alive("audio %s" % tag)
    tap_xy(n["cx"], n["cy"])  # pause (or nothing if it ended / failed)
    sleep(1)


def audio_test():
    """The audio button: paste a link, the audio appears with a play button, play it for a few seconds."""
    for tag, url in AUDIO_LINKS:
        if not add_audio(url, tag):
            return
        play_audios(tag, 20 if tag == "mp3" else 10)


def pick_photo(name, index=1, opener="IV_diary_photo"):
    """Adds one picture from the phone gallery to the diary that is open.
    The Android photo picker has no file names: the pictures are chosen by their place in the grid
    (newest first; place 0 is a screenshot, 1 and 2 are the test pictures)."""
    if not tap(rid=opener):
        return False
    sleep(2)
    show("photo_sheet_%s" % name, full=True)
    if not tap(rid="IV_diary_photo_select_a_photo"):
        return False
    sleep(3)
    show("photo_chooser_%s" % name, full=True)
    for label in ("Files", "Documents", "Photos"):
        n = find(text=label, contains=False)
        if n:
            tap_xy(n["cx"], n["cy"])
            sleep(3)
            break
    # the "Always / Just once" question of the system
    n = find(text="Just once", contains=False)
    if n:
        tap_xy(n["cx"], n["cy"])
        sleep(3)
    show("photo_picker_%s" % name, full=True)
    thumbs = [n for n in nodes() if n["rid"].endswith("icon_thumbnail")]
    log("   picker thumbnails: %d" % len(thumbs))
    if thumbs:
        pick = thumbs[min(index, len(thumbs) - 1)]
        tap_xy(pick["cx"], pick["cy"])
        sleep(2)
        # the picker may ask to confirm the choice
        # the button says "Add (1)" in the Android photo picker
        for label in ("Add (", "Add", "Select", "Done"):
            n = find(text=label, contains=label == "Add (")
            if n:
                tap_xy(n["cx"], n["cy"])
                break
    elif not tap(text=name):
        show("photo_picker_notfound_%s" % name, full=True)
        key(4)
        return False
    sleep(5)
    show("photo_added_%s" % name, full=True)
    return True


def photos_test():
    """Two pictures (one wide, one tall) go into the diary; the second one becomes the cover with its star."""
    os.makedirs("%s/img" % OUT, exist_ok=True)
    make_png("%s/img/foto_ancha.png" % OUT, 900, 600, (200, 30, 30))
    make_png("%s/img/foto_alta.png" % OUT, 600, 900, (20, 60, 200))
    adb("shell", "mkdir", "-p", "/sdcard/Pictures")
    for name in ("foto_ancha.png", "foto_alta.png"):
        subprocess.run(["adb", "push", "%s/img/%s" % (OUT, name), "/sdcard/Pictures/%s" % name], capture_output=True)
        adb("shell", "am", "broadcast", "-a", "android.intent.action.MEDIA_SCANNER_SCAN_FILE",
            "-d", "file:///sdcard/Pictures/%s" % name)
    sleep(4)
    pick_photo("foto_ancha", 2)
    pick_photo("foto_alta", 1)
    stars = [n for n in nodes() if n["rid"].endswith("IV_diary_photo_thumbnail")]
    log("   stars found: %d" % len(stars))
    show("photos_in_diary", full=True)
    if len(stars) >= 2:
        tap_xy(stars[1]["cx"], stars[1]["cy"])
        sleep(2)
        show("second_star_pressed")
    # scroll to the top to see the cover
    adb("shell", "input", "swipe", "540", "500", "540", "1900", "300")
    sleep(1)
    show("cover_with_photo", full=True)


def pull_db(dest_dir):
    """Copies the database of the app (debug build) to the computer, with its -wal / -shm files."""
    os.makedirs(dest_dir, exist_ok=True)
    got = []
    for name in ("mydiary.db", "mydiary.db-wal", "mydiary.db-shm"):
        r = subprocess.run(["adb", "exec-out", "run-as", PKG, "cat", "databases/" + name], capture_output=True)
        if r.stdout:
            with open("%s/%s" % (dest_dir, name), "wb") as f:
                f.write(r.stdout)
            got.append(name)
    return "%s/mydiary.db" % dest_dir if "mydiary.db" in got else None


def db_check():
    """Prints the saved entries (to see the saved formats, the tags and the chosen cover photo)."""
    import sqlite3
    path = pull_db("%s/db" % OUT)
    if not path:
        log("   DB check: could not copy the database")
        return
    try:
        con = sqlite3.connect(path)
        for row in con.execute("select item_ref_diary_id, diary_item_type, diary_item_content from diary_item_entry_v2 order by item_ref_diary_id, diary_item_position"):
            log("   DB item: %r" % (row,))
        for row in con.execute("select _id, diary_title, diary_tags, diary_location, diary_thumbnail from diary_entry_v2"):
            log("   DB entry: %r" % (row,))
        con.close()
    except Exception as e:
        log("   DB check failed: %r" % (e,))


def report_edit_bar(label):
    """Says whether the buttons of the edit bar are inside the screen (not hidden by the keyboard)."""
    size = adb("shell", "wm", "size").strip().split(":")[-1].strip()
    h = int(size.split("x")[-1]) if "x" in size else 0
    for rid in ("IV_diary_bold", "IV_diary_plus", "IV_diary_save"):
        n = find(rid=rid)
        if n is None:
            log("   EDIT BAR %s: %s not in the screen tree" % (label, rid))
        else:
            kb = adb("shell", "dumpsys", "input_method").count("mInputShown=true")
            log("   EDIT BAR %s: %s at y=%d (screen height %d, keyboard shown=%s)" % (label, rid, n["cy"], h, kb > 0))


def location_test():
    """The permission dialog of the location, then a fake position from the emulator."""
    # the place is on the cover now: go to the top of the page, tap it, then "Use my location" of the little window
    for _ in range(4):
        adb("shell", "input", "swipe", "540", "900", "540", "2000", "250")
        sleep(0.8)
    if not tap(rid="TV_diary_location"):
        log("   NO LOCATION TEXT ON THE COVER")
        return
    sleep(2)
    show("location_dialog", full=True)
    if not tap(text="Use my location"):
        log("   NO 'Use my location' BUTTON")
        return
    sleep(2)
    show("location_permission_dialog", full=True)
    for text in ("While using the app", "Only this time", "Allow", "ALLOW"):
        n = find(text=text)
        if n:
            tap_xy(n["cx"], n["cy"])
            break
    adb("emu", "geo", "fix", "-3.7038", "40.4168")  # Madrid
    sleep(6)
    show("location_after", full=True)
    # the place name can be typed by hand
    dismiss_dialogs = find(text="Ok", contains=False)
    if dismiss_dialogs:
        tap_xy(dismiss_dialogs["cx"], dismiss_dialogs["cy"])


def camera_test():
    """The camera button must open the camera app of the phone (or say there is none), never crash."""
    if not tap(rid="IV_diary_photo"):
        return
    sleep(2)
    show("photo_sheet", full=True)
    if tap(rid="IV_diary_photo_add_a_photo"):
        sleep(4)
        show("camera_app", full=True)
        key(4)
        sleep(1)
    # make sure we are back in the app
    n = find(rid="IV_diary_save")
    if n is None:
        key(4)
        sleep(1)


def calendar_test():
    """The calendar page (page-curl effect) draws and can be flipped."""
    if not tap(rid="But_diary_topbar_calendar"):
        return
    sleep(2)
    show("calendar", full=True)
    adb("shell", "input", "swipe", "900", "1100", "150", "1100", "400")
    sleep(2)
    show("calendar_flipped")


def open_entries():
    calendar_test()
    tap(rid="But_diary_topbar_entries")
    sleep(2)
    show("entries")
    n = find(text="Prueba negrita")
    if n:
        tap_xy(n["cx"], n["cy"])
        sleep(3)
        show("viewer", full=True)
        alive("viewer")
        # open the first photo: the complete picture must be seen (no cut)
        photo = find(rid="SDV_diary_new_photo")
        if photo:
            tap_xy(photo["cx"], photo["cy"])
            sleep(4)
            show("photo_opened", full=True)
            alive("photo opened")
            key(4)
            sleep(2)
        key(4)
        sleep(1)


def settings():
    key(4)
    sleep(1)
    key(4)
    sleep(2)
    dismiss_intro()
    tap(rid="IV_main_setting")
    sleep(2)
    show("main_settings", full=True)


def picker_save():
    """Android's 'save as' window: press Save."""
    show("picker_save", full=True)
    for rid in ("com.android.documentsui:id/container_save", "com.android.documentsui:id/save"):
        n = find(rid=rid)
        if n:
            tap_xy(n["cx"], n["cy"])
            return True
    return tap(text="save")


def backup_test():
    key(4)
    sleep(1)
    dismiss_intro()
    if not tap(rid="IV_main_setting"):
        return
    sleep(2)
    if not tap(rid="IV_main_setting_backup"):
        show("no_backup_button", full=True)
        return
    sleep(2)
    show("backup_screen", full=True)
    tap(rid="TV_backup_export_src")
    sleep(3)
    picker_save()
    sleep(2)
    show("backup_after_save_as", full=True)
    tap(rid="But_backup_export")
    sleep(5)
    show("backup_exported", full=True)
    # import the same file
    tap(rid="TV_backup_import_src")
    sleep(3)
    show("picker_open", full=True)
    n = find(text=".zip")
    if n:
        tap_xy(n["cx"], n["cy"])
        sleep(2)
        show("backup_import_chosen", full=True)
        tap(rid="But_backup_import")
        sleep(5)
        show("backup_imported", full=True)


step("launch", launch)
step("search", search_test)
step("drag topics", drag_test)
step("relaunch", restart)
step("write an entry", write_entry)
step("open the entries", open_entries)
def seed_db():
    """Adds many entries (2024-2026) to the diary topic, straight into the database, to try the scroll bar."""
    import sqlite3, datetime
    adb("shell", "am", "force-stop", PKG)
    sleep(2)
    path = pull_db("%s/seed" % OUT)
    if not path:
        log("   seed: could not copy the database")
        return False
    con = sqlite3.connect(path)
    # the topic that already has the sample entry is the one called DIARY (the one the steps open)
    topic = con.execute("select diary_ref_topic_id from diary_entry_v2 order by _id limit 1").fetchone()
    log("   seed: topics = %s" % con.execute("select _id, topic_name, topic_type from topic_entry").fetchall())
    if not topic:
        topic = con.execute("select _id from topic_entry where topic_type = 1 order by _id limit 1").fetchone()
    if not topic:
        log("   seed: no diary topic")
        return False
    topic_id = topic[0]
    start = datetime.datetime(2024, 1, 5, 12, 0)
    for i in range(60):
        when = start + datetime.timedelta(days=i * 17)
        title = "Nota de prueba %d" % (i + 1)
        text = "Texto numero %d de la prueba" % (i + 1)
        if i == 16:
            text = "Hoy vi una mariposa muy bonita en el jardin"
        if i == 33:
            title = "Mariposa azul"
        if i == 45:
            text = "La CANCION favorita de la ma\u00f1ana"
        cur = con.execute("insert into diary_entry_v2 (diary_time, diary_title, diary_mood, diary_weather, diary_attachment, diary_ref_topic_id, diary_location, diary_tags, diary_thumbnail) values (?,?,?,?,?,?,?,?,?)",
                          (int(when.timestamp() * 1000), title, 0, 0, 0, topic_id, "", ",prueba," if i % 3 == 0 else "", ""))
        con.execute("insert into diary_item_entry_v2 (diary_item_type, diary_item_position, diary_item_content, item_ref_diary_id) values (0, 0, ?, ?)", (text, cur.lastrowid))
    # a second diary (to try move / copy)
    color = con.execute("select topic_color from topic_entry where _id = ?", (topic_id,)).fetchone()
    cur = con.execute("insert into topic_entry (topic_name, topic_type, topic_color) values (?,?,?)",
                      ("Otro diario", 1, color[0] if color else -12627531))
    other_topic = cur.lastrowid
    con.execute("insert into topic_order (topic_order_order_in_parent, topic_order_ref_topic_id) values (?,?)", (0, other_topic))
    log("   seed: second diary 'Otro diario' = topic %s" % other_topic)
    # "a day like today": the same day, one and two years ago
    now = datetime.datetime.now().replace(hour=12, minute=0, second=0, microsecond=0)
    for years, title, text in ((1, "Recuerdo de hace un a\u00f1o", "Hace un a\u00f1o escribi esto en la playa"),
                               (2, "Recuerdo de hace dos a\u00f1os", "Dos a\u00f1os atras fue un dia muy bonito")):
        try:
            when = now.replace(year=now.year - years)
        except ValueError:
            when = now.replace(year=now.year - years, day=28)
        cur = con.execute("insert into diary_entry_v2 (diary_time, diary_title, diary_mood, diary_weather, diary_attachment, diary_ref_topic_id, diary_location, diary_tags, diary_thumbnail) values (?,?,?,?,?,?,?,?,?)",
                          (int(when.timestamp() * 1000), title, 0, 0, 0, topic_id, "", "", ""))
        con.execute("insert into diary_item_entry_v2 (diary_item_type, diary_item_position, diary_item_content, item_ref_diary_id) values (0, 0, ?, ?)", (text, cur.lastrowid))
    # entries of the last days, with a photo each (for the month calendar)
    global SEED_PHOTOS
    SEED_PHOTOS = []
    for k, days in enumerate((1, 2, 4)):
        when = now - datetime.timedelta(days=days)
        name = "seedphoto%d.png" % k
        # day 1: rainy, no place; day 2: cloudy, with a place and a tag; day 3: sunny, no place
        weather = (3, 1, 0)[k]
        place = "Ciudad de Mexico" if k == 1 else ""
        tags = ",playa," if k == 1 else ""
        cur = con.execute("insert into diary_entry_v2 (diary_time, diary_title, diary_mood, diary_weather, diary_attachment, diary_ref_topic_id, diary_location, diary_tags, diary_thumbnail) values (?,?,?,?,?,?,?,?,?)",
                          (int(when.timestamp() * 1000), "Foto del dia %d" % (k + 1), 0, weather, 1, topic_id, place, tags, ""))
        con.execute("insert into diary_item_entry_v2 (diary_item_type, diary_item_position, diary_item_content, item_ref_diary_id) values (1, 0, ?, ?)", (name, cur.lastrowid))
        con.execute("insert into diary_item_entry_v2 (diary_item_type, diary_item_position, diary_item_content, item_ref_diary_id) values (0, 1, ?, ?)", (" Texto de la foto %d" % (k + 1), cur.lastrowid))
        SEED_PHOTOS.append((topic_id, cur.lastrowid, name, k))
    con.commit()
    con.execute("pragma wal_checkpoint(truncate)")
    con.execute("pragma journal_mode=delete")
    con.commit()
    con.close()
    # put it back: one single file, no -wal / -shm
    adb("shell", "run-as", PKG, "rm", "-f", "databases/mydiary.db-wal", "databases/mydiary.db-shm")
    # one single string for the phone shell (otherwise the quotes of sh -c are lost and nothing is written)
    with open(path, "rb") as f:
        r = subprocess.run(["adb", "shell", "run-as %s sh -c 'cat > databases/mydiary.db'" % PKG],
                           stdin=f, capture_output=True, text=True)
    log("   seed push: rc=%s err=%r" % (r.returncode, (r.stderr or "")[:200]))
    size = adb("shell", "run-as", PKG, "ls", "-l", "databases/").strip()
    log("   seed: databases/ = %s" % size.replace("\n", " | ")[:300])
    log("   seed: 60 entries added to topic %s" % topic_id)
    # the photos of the entries with a photo go to the folder of each entry: diary/topic/entry/
    for topic, diary, name, k in SEED_PHOTOS:
        local = "%s/%s" % (OUT, name)
        make_png(local, 400, 300, ((60 + k * 70) % 200, 40 + k * 50, 160 - k * 40))
        folder = "/sdcard/Android/data/%s/files/diary/%s/%s" % (PKG, topic, diary)
        adb("shell", "mkdir", "-p", folder)
        out = subprocess.run(["adb", "push", local, folder + "/" + name], capture_output=True, text=True)
        log("   seed photo: %s -> rc=%s %s" % (folder + "/" + name, out.returncode, (out.stderr or out.stdout).strip()[:120]))
    return True


def seed_and_scroll():
    """The list of entries with many entries: month names, the year chip and the scroll bar with its label."""
    if not seed_db():
        return
    # the first time the app is opened in a day, the memories of this day (other years) are shown by themselves
    restart("after_seed_first_open")
    n = find(text="DIARY")
    if not n:
        show("seed_no_diary_topic", full=True)
        return
    tap_xy(n["cx"], n["cy"])
    sleep(3)
    dismiss_intro()
    tap(rid="But_diary_topbar_entries")
    sleep(2)
    show("seed_entries_list", full=True)
    alive("seed list")
    rv = find(rid="RecyclerView_entries")
    if not rv:
        return
    x1, y1, x2, y2 = rv["b"]
    # a small scroll: the handle of the scroll bar appears on the right side
    adb("shell", "input", "swipe", str(x2 // 2), str(y2 - 200), str(x2 // 2), str(y2 - 500), "250")
    sleep(0.3)
    show("seed_scrolled_handle")
    # drag the handle (at the right edge, near the top) down along the edge
    proc = subprocess.Popen(["adb", "shell", "input", "swipe", str(x2 - 12), str(y1 + 45), str(x2 - 12), str(y1 + (y2 - y1) // 2), "2500"])
    sleep(1.5)
    show("seed_dragging_handle")
    proc.wait()
    sleep(1)
    show("seed_after_drag")
    alive("seed drag")


def global_search_test():
    """Search in the main page: a word that is in the text of a note and a word that is in a title."""
    restart()
    for word in ("mariposa", "cancion", "foto"):
        if not tap(rid="EDT_main_topic_search"):
            return
        type_text(word)
        sleep(3)
        show("search_notes_%s" % word, full=True)
        ids = [n["rid"].split("/")[-1] for n in nodes()]
        log("   search cards for %r: titles=%d snippets=%d thumbnails=%d placeholders=%d" % (
            word, ids.count("TV_entries_item_title"), ids.count("TV_entries_item_snippet"),
            ids.count("SDV_entries_item_thumbnail"), ids.count("IV_entries_item_thumbnail_placeholder")))
        alive("search %s" % word)
        if word == "mariposa":
            n = find(text="Mariposa azul") or find(text="mariposa")
            if n:
                tap_xy(n["cx"], n["cy"])
                sleep(4)
                show("search_opened_note", full=True)
                alive("search open note")
                key(4)
                sleep(1)
                key(4)
                sleep(2)
        # clear the box
        tap(rid="EDT_main_topic_search")
        for _ in range(len(word) + 1):
            key(67)
        sleep(1)
    # leave the app inside the topic, like the steps that follow expect
    restart()
    n = find(text="DIARY")
    if n:
        tap_xy(n["cx"], n["cy"])
        sleep(3)
        dismiss_intro()


def open_diary_topic():
    restart()
    n = find(text="DIARY")
    if not n:
        show("no_diary_topic", full=True)
        return False
    tap_xy(n["cx"], n["cy"])
    sleep(3)
    dismiss_intro()
    tap(rid="But_diary_topbar_entries")
    sleep(2)
    return True


def today_test():
    """The "a day like today" card of the main page, the list of memories, and opening one."""
    restart()
    show("main_today_card", full=True)
    if not tap(rid="LL_main_today"):
        log("   NO TODAY CARD")
        return
    sleep(2)
    show("today_dialog", full=True)
    n = find(text="Recuerdo de hace un a\u00f1o")
    if n:
        tap_xy(n["cx"], n["cy"])
        sleep(4)
        show("today_opened_entry", full=True)
        alive("today open")
        key(4)
        sleep(1)
        key(4)
        sleep(2)


def plus(label):
    """Checklist, post-it, table, link and audio are in the "+" button of the edit bar."""
    if not tap(rid="IV_diary_plus"):
        log("   NO PLUS BUTTON")
        return False
    sleep(1)
    return tap_menu_item(label)


def tap_menu_item(prefix):
    n = find(text=prefix)
    if not n:
        log("   menu item not found: %s" % prefix)
        show("menu_item_missing", full=True)
        return False
    tap_xy(n["cx"], n["cy"])
    sleep(1)
    return True


def move_copy_test():
    """Inside an entry: copy it to the other diary, then move it there (the photos go with it)."""
    if not open_diary_topic():
        return
    show("mc_entries", full=True)
    n = find(text="Prueba negrita")
    if not n:
        log("   mc: entry not found")
        return
    tap_xy(n["cx"], n["cy"])
    sleep(3)
    show("mc_viewer", full=True)
    if not tap(rid="IV_diary_move"):
        log("   NO MOVE BUTTON")
        return
    sleep(1)
    show("mc_menu", full=True)
    if tap_menu_item("Copy to") and find(text="Otro diario"):
        show("mc_copy_list", full=True)
        tap_menu_item("Otro diario")
        sleep(2)
        show("mc_copied", full=True)
    # now move the original
    if tap(rid="IV_diary_move"):
        sleep(1)
        if tap_menu_item("Move to"):
            show("mc_move_list", full=True)
            tap_menu_item("Otro diario")
            sleep(3)
            show("mc_after_move", full=True)
            alive("move")
    import sqlite3
    path = pull_db("%s/mc" % OUT)
    if path:
        con = sqlite3.connect(path)
        for row in con.execute("select d._id, d.diary_title, t.topic_name, d.diary_ref_topic_id from diary_entry_v2 d join topic_entry t on t._id = d.diary_ref_topic_id where d.diary_title = 'Prueba negrita'"):
            log("   mc DB: %r" % (row,))
        for row in con.execute("select item_ref_diary_id, diary_item_type, substr(diary_item_content, 1, 30) from diary_item_entry_v2 where item_ref_diary_id in (select _id from diary_entry_v2 where diary_title = 'Prueba negrita') order by item_ref_diary_id, diary_item_position"):
            log("   mc DB item: %r" % (row,))
        con.close()
    log("   mc files: %s" % adb("shell", "ls", "-R", "/sdcard/Android/data/%s/files/diary" % PKG).replace("\n", " | ")[:1500])
    # the other diary: the entry (and its copy) must be there with their photos
    restart()
    n = find(text="Otro diario")
    if n:
        tap_xy(n["cx"], n["cy"])
        sleep(3)
        dismiss_intro()
        tap(rid="But_diary_topbar_entries")
        sleep(2)
        show("mc_other_diary_list", full=True)
        n = find(text="Prueba negrita")
        if n:
            tap_xy(n["cx"], n["cy"])
            sleep(4)
            show("mc_other_viewer", full=True)
            alive("other viewer")


def calendar_month_test():
    """The month view of the calendar: days with a photo show the picture."""
    if not open_diary_topic():
        return
    if not tap(rid="But_diary_topbar_calendar"):
        return
    sleep(2)
    if not tap(rid="FAB_calendar_change_mode"):
        show("no_calendar_fab", full=True)
        return
    sleep(5)
    show("calendar_month", full=True)
    alive("calendar month")


def close_viewer():
    """Closes the entry window (BACK once; the list of entries must be visible after it)."""
    key(4)
    sleep(1)
    if not find(rid="RecyclerView_entries"):
        key(4)
        sleep(1)


def report_cover(label):
    ids = node_ids()
    log("   COVER %s: trash button visible=%s, move button visible=%s, old location button visible=%s, old clear button visible=%s"
        % (label, "IV_diary_delete" in ids, "IV_diary_move" in ids, "IV_diary_location" in ids, "IV_diary_clear" in ids))
    log("   COVER %s: weather icon=%s weather word=%r | place icon=%s place text=%r | tag chip=%r pencil=%s | crop(cover)=%s crop(photos)=%d | tags box (EDT_diary_tags) visible=%s"
        % (label, "IV_diary_weather" in ids, node_text("TV_diary_weather"),
           "IV_diary_location_name_icon" in ids, node_text("TV_diary_location"),
           node_text("TV_diary_cover_tag"), "IV_diary_cover_tag_add" in ids,
           "IV_diary_cover_crop" in ids,
           len([n for n in nodes() if n["rid"].endswith("IV_diary_photo_crop")]),
           "EDT_diary_tags" in ids))
    cover = find(rid="RL_diary_info")
    if cover:
        x1, y1, x2, y2 = cover["b"]
        log("   COVER %s: size %dx%d (ratio width/height = %.3f, 3:4 = 0.750)" % (label, x2 - x1, y2 - y1, (x2 - x1) / max(1, (y2 - y1))))
    title = find(rid="TV_diary_cover_title")
    if title:
        log("   COVER %s: title text=%r" % (label, title["text"]))


def long_press_entry(title):
    n = find(text=title)
    if not n:
        log("   entry not found: %s" % title)
        return False
    adb("shell", "input", "swipe", str(n["cx"]), str(n["cy"]), str(n["cx"]), str(n["cy"]), "1100")
    sleep(3)
    return True


def crop_confirm():
    """UCrop screen: press the check mark of its toolbar."""
    for kind, val in (("rid", "menu_crop"), ("desc", "Crop")):
        n = find(rid=val) if kind == "rid" else find(desc=val)
        if n:
            log("   crop confirm found by %s=%s @%d,%d" % (kind, val, n["cx"], n["cy"]))
            tap_xy(n["cx"], n["cy"])
            return True
    log("   crop confirm NOT found")
    return False


def cover_test():
    """The cover of an entry: weather icon only, no empty place, 4:3 size, tags with the pencil, crop 4:3."""
    import sqlite3
    if not open_diary_topic():
        return
    # reading mode: day 1 (rainy, no place) and day 2 (cloudy, place + tag)
    for title in ("Foto del dia 1", "Foto del dia 2"):
        n = find(text=title)
        if not n:
            log("   cover: entry not found: %s" % title)
            continue
        tap_xy(n["cx"], n["cy"])
        sleep(4)
        show("cover_read_" + title[-1], full=True)
        report_cover("reading '%s'" % title)
        close_viewer()
    # edit mode (long press) on day 2
    if not long_press_entry("Foto del dia 2"):
        return
    show("cover_edit", full=True)
    report_cover("editing 'Foto del dia 2'")
    # tags only with the pencil
    if tap(rid="IV_diary_cover_tag_add"):
        sleep(2)
        show("cover_tags_dialog", full=True)
        type_text(" viaje")
        show("cover_tags_typed")
        tap(rid="android:id/button1")
        sleep(2)
        close_keyboard()
        show("cover_tags_after", full=True)
        report_cover("after the pencil")
    else:
        log("   NO PENCIL BUTTON")
    # choose the visible part of a photo of the entry (4:3): nothing is cut
    for _ in range(3):
        if find(rid="IV_diary_photo_crop"):
            break
        adb("shell", "input", "swipe", "540", "1700", "540", "900", "300")
        sleep(1.5)
    old_files = adb("shell", "ls", "-R", "/sdcard/Android/data/%s/files/diary/editCache" % PKG).replace("\n", " | ")[:600]
    log("   area: editCache before = %s" % old_files)
    if tap(rid="IV_diary_photo_crop"):
        sleep(4)
        show("area_screen_body", full=True)
        log("   area screen: done button=%s center button=%s view=%s" % (
            bool(find(rid="But_area_done")), bool(find(rid="But_area_center")), bool(find(rid="APV_area"))))
        # move the photo with one finger, zoom with the keyboard-less emulator is not possible, so only a drag
        adb("shell", "input", "swipe", "700", "1000", "300", "1000", "400")
        sleep(1)
        show("area_screen_body_moved")
        if tap(rid="But_area_done"):
            sleep(4)
            show("area_done_body", full=True)
            alive("area of a photo")
        else:
            key(4)
            sleep(2)
    else:
        log("   NO PHOTO AREA BUTTON")
        show("no_photo_area", full=True)
    log("   area: editCache after = %s" % adb("shell", "ls", "-R", "/sdcard/Android/data/%s/files/diary/editCache" % PKG).replace("\n", " | ")[:600])
    # the area button of the cover (go to the top first): choose the part that the cover shows
    for _ in range(3):
        adb("shell", "input", "swipe", "540", "900", "540", "1800", "300")
        sleep(1)
    show("cover_top_again", full=True)
    if tap(rid="IV_diary_cover_crop"):
        sleep(4)
        show("area_screen_cover", full=True)
        adb("shell", "input", "swipe", "500", "1300", "500", "900", "400")
        sleep(1)
        if tap(rid="But_area_done"):
            sleep(4)
            show("area_done_cover", full=True)
            alive("area of the cover")
        else:
            key(4)
            sleep(2)
    else:
        log("   NO COVER AREA BUTTON")
    # save and look at the database
    close_keyboard()
    if tap(rid="IV_diary_save"):
        sleep(4)
        show("cover_saved")
    path = pull_db("%s/cover" % OUT)
    if path:
        con = sqlite3.connect(path)
        for row in con.execute("select _id, diary_title, diary_tags, diary_location, diary_thumbnail from diary_entry_v2 where diary_title like 'Foto del dia%'"):
            log("   cover DB entry: %r" % (row,))
        for row in con.execute("select item_ref_diary_id, diary_item_type, substr(diary_item_content,1,40), diary_item_area from diary_item_entry_v2 where diary_item_type = 1 and item_ref_diary_id in (select _id from diary_entry_v2 where diary_title like 'Foto del dia%') order by 1"):
            log("   cover DB photo item: %r" % (row,))
        con.close()
    log("   cover files: %s" % adb("shell", "ls", "-R", "/sdcard/Android/data/%s/files/diary" % PKG).replace("\n", " | ")[:1500])
    # read it again: the new tags are there
    restart()
    if open_diary_topic():
        n = find(text="Foto del dia 2")
        if n:
            tap_xy(n["cx"], n["cy"])
            sleep(4)
            show("cover_read_again", full=True)
            report_cover("reading again 'Foto del dia 2'")
            alive("cover read again")


def profile_prefs(name=None):
    """Reads (or, with name, rewrites) the name of the profile directly in the shared preferences of the app."""
    adb("shell", "am", "force-stop", PKG)
    sleep(1)
    if name is not None:
        xml = "<?xml version='1.0' encoding='utf-8' standalone='yes' ?><map><string name=\"YOUR_NAME_IS\">%s</string></map>" % name
        r = subprocess.run(["adb", "shell", "run-as %s sh -c 'cat > shared_prefs/PROFILE.xml'" % PKG],
                           input=xml, capture_output=True, text=True)
        log("   profile prefs written (%s): rc=%s %r" % (name, r.returncode, (r.stderr or "")[:100]))
    return adb("shell", "run-as", PKG, "cat", "shared_prefs/PROFILE.xml").strip()


def config_prefs(changes=None):
    """Reads (or changes) the settings of the app that are not the profile (dark mode, sounds, vibration, notebook
    sheet) directly in its shared preferences. changes = {"KEY": ("int" or "boolean", value)}."""
    import re
    adb("shell", "am", "force-stop", PKG)
    sleep(1)
    xml = adb("shell", "run-as", PKG, "cat", "shared_prefs/CONFIG.xml")
    if changes:
        if not xml.strip().startswith("<?xml"):
            xml = "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n</map>\n"
        for name in changes:
            xml = re.sub(r'\s*<(?:int|boolean)\s+name="%s"[^>]*/>' % name, "", xml)
        lines = "".join('    <%s name="%s" value="%s" />\n' % (kind, name, value) for name, (kind, value) in changes.items())
        xml = xml.replace("</map>", lines + "</map>")
        r = subprocess.run(["adb", "shell", "run-as %s sh -c 'cat > shared_prefs/CONFIG.xml'" % PKG],
                           input=xml, capture_output=True, text=True)
        log("   config prefs written: rc=%s %r" % (r.returncode, (r.stderr or "")[:100]))
        xml = adb("shell", "run-as", PKG, "cat", "shared_prefs/CONFIG.xml")
    return xml


def config_summary(xml):
    import re
    keys = ("CONFIG_NIGHT_MODE", "CONFIG_SOUND_ON", "CONFIG_SOUND_VOLUME", "CONFIG_VIBRATION_ON", "CONFIG_NOTEBOOK_PAPER")
    out = {}
    for k in keys:
        m = re.search(r'name="%s"\s+value="([^"]*)"' % k, xml)
        out[k] = m.group(1) if m else None
    return out


CONFIG_SPECIAL = {"CONFIG_NIGHT_MODE": ("int", 2), "CONFIG_SOUND_ON": ("boolean", "false"),
                  "CONFIG_SOUND_VOLUME": ("int", 35), "CONFIG_VIBRATION_ON": ("boolean", "false"),
                  "CONFIG_NOTEBOOK_PAPER": ("boolean", "true")}
CONFIG_DEFAULT = {"CONFIG_NIGHT_MODE": ("int", 1), "CONFIG_SOUND_ON": ("boolean", "true"),
                  "CONFIG_SOUND_VOLUME": ("int", 60), "CONFIG_VIBRATION_ON": ("boolean", "true"),
                  "CONFIG_NOTEBOOK_PAPER": ("boolean", "false")}


def backup_content_test():
    """Full backup: the zip must have the settings, the pictures and the backgrounds; importing must restore them."""
    import json, zipfile, glob
    # only one backup file in Downloads (the one of this test)
    adb("shell", "sh", "-c", "'rm -f /sdcard/Download/MyDiaryBackup_*.zip'")
    # something to save: the name, a profile picture and the background of the diary topic
    profile_prefs("Nombre Prueba")
    # dark mode, sounds, vibration and the notebook sheet must travel in the backup too
    log("   CONFIG before: %s" % config_summary(config_prefs()))
    log("   CONFIG special values written: %s" % config_summary(config_prefs(CONFIG_SPECIAL)))
    topic = None
    pull = pull_db("%s/bk" % OUT)
    if pull:
        import sqlite3
        con = sqlite3.connect(pull)
        row = con.execute("select _id from topic_entry where topic_name = 'DIARY' limit 1").fetchone()
        topic = row[0] if row else None
        con.close()
    base = "/sdcard/Android/data/%s/files" % PKG
    make_png("%s/bgtest.png" % OUT, 300, 200, (200, 60, 60))
    adb("shell", "mkdir", "-p", base + "/setting")
    subprocess.run(["adb", "push", "%s/bgtest.png" % OUT, base + "/setting/custom_profile_picture_bg"], capture_output=True)
    if topic is not None:
        adb("shell", "mkdir", "-p", "%s/diary/%s" % (base, topic))
        subprocess.run(["adb", "push", "%s/bgtest.png" % OUT, "%s/diary/%s/custom_topic_bg" % (base, topic)], capture_output=True)
    adb("shell", "mkdir", "-p", base + "/memo/99")
    subprocess.run(["adb", "push", "%s/bgtest.png" % OUT, base + "/memo/99/custom_topic_bg"], capture_output=True)
    restart()
    # export (like backup_test, but we keep the file)
    if not tap(rid="IV_main_setting"):
        show("bk_no_setting", full=True)
        return
    sleep(2)
    if not tap(rid="IV_main_setting_backup"):
        return
    sleep(2)
    tap(rid="TV_backup_export_src")
    sleep(3)
    picker_save()
    sleep(2)
    tap(rid="But_backup_export")
    sleep(6)
    show("bk_exported", full=True)
    found = adb("shell", "ls", "/sdcard/Download/").split()
    found = ["/sdcard/Download/" + f for f in found if f.startswith("MyDiaryBackup_") and f.endswith(".zip")]
    log("   backup files on the phone: %s" % found)
    if not found:
        return
    newest = sorted(found)[-1]
    local = "%s/exported.zip" % OUT
    subprocess.run(["adb", "pull", newest, local], capture_output=True)
    try:
        z = zipfile.ZipFile(local)
        names = z.namelist()
        log("   zip has %d files: %s" % (len(names), names[:60]))
        log("   zip: settings folder=%s memo bg=%s diary bg=%s editCache=%s temp=%s" % (
            any(n.startswith("setting/") for n in names),
            any(n.startswith("memo/") and n.endswith("custom_topic_bg") for n in names),
            any(n.startswith("diary/") and n.endswith("custom_topic_bg") for n in names),
            any("editCache" in n for n in names), any("/temp/" in n for n in names)))
        data = json.loads(z.read("backup.json").decode("utf-8"))
        log("   backup.json keys: %s" % list(data.keys()))
        log("   backup.json settings: %s" % json.dumps(data.get("settings"), ensure_ascii=False)[:600])
    except Exception as e:
        log("   zip read failed: %r" % (e,))
    # change the name, then import the file: the name must come back
    log("   profile before the change: %s" % profile_prefs("Otro Nombre")[:300])
    log("   CONFIG back to the default values: %s" % config_summary(config_prefs(CONFIG_DEFAULT)))
    restart()
    if not tap(rid="IV_main_setting") or not tap(rid="IV_main_setting_backup"):
        return
    sleep(2)
    tap(rid="TV_backup_import_src")
    sleep(3)
    n = find(text=".zip")
    if n:
        tap_xy(n["cx"], n["cy"])
        sleep(2)
        tap(rid="But_backup_import")
        sleep(8)
        show("bk_imported", full=True)
    log("   profile after import: %s" % profile_prefs()[:300])
    log("   CONFIG after import (must be the special values: 2 / false / 35 / false / true): %s" % config_summary(config_prefs()))
    listing = adb("shell", "find", base + "/setting/", base + "/memo/", base + "/diary/", "-name", "custom_*")
    log("   backgrounds / pictures after import: %s" % listing.replace("\n", " | "))
    import sqlite3
    path = pull_db("%s/bk2" % OUT)
    if path:
        con = sqlite3.connect(path)
        for row in con.execute("select t._id, t.topic_name, t.topic_type, (select count(*) from diary_entry_v2 d where d.diary_ref_topic_id = t._id) from topic_entry t order by t._id"):
            log("   topic after import: %r" % (row,))
        # the part of the photos that is seen has to travel with the backup
        for row in con.execute("select item_ref_diary_id, diary_item_content, diary_item_area from diary_item_entry_v2 where diary_item_area is not null and diary_item_area != '' order by 1"):
            log("   AREA after import: %r" % (row,))
        con.close()
    log("   CONFIG put back to the default values: %s" % config_summary(config_prefs(CONFIG_DEFAULT)))
    restart("bk_after_import")
    alive("backup content")


def hide_today_test():
    """When no entry was written on this day in other years, the card 'A day like today' is not shown."""
    import sqlite3
    restart()
    log("   today card before (must be True): %s" % bool(find(rid="LL_main_today")))
    adb("shell", "am", "force-stop", PKG)
    sleep(2)
    path = pull_db("%s/hide" % OUT)
    if not path:
        log("   hide: could not copy the database")
        return
    con = sqlite3.connect(path)
    ids = [r[0] for r in con.execute("select _id from diary_entry_v2 where diary_title like 'Recuerdo de hace%'")]
    for i in ids:
        con.execute("delete from diary_item_entry_v2 where item_ref_diary_id = ?", (i,))
        con.execute("delete from diary_entry_v2 where _id = ?", (i,))
    con.commit()
    con.execute("pragma wal_checkpoint(truncate)")
    con.execute("pragma journal_mode=delete")
    con.commit()
    con.close()
    adb("shell", "run-as", PKG, "rm", "-f", "databases/mydiary.db-wal", "databases/mydiary.db-shm")
    with open(path, "rb") as f:
        r = subprocess.run(["adb", "shell", "run-as %s sh -c 'cat > databases/mydiary.db'" % PKG],
                           stdin=f, capture_output=True, text=True)
    log("   hide: removed %d memories, push rc=%s" % (len(ids), r.returncode))
    restart("today_hidden")
    sleep(2)
    show("today_hidden_main", full=True)
    log("   today card after (must be False): %s" % bool(find(rid="LL_main_today")))
    log("   today dialog opened by itself (must be False): %s" % bool(find(rid="TV_today_title")))
    alive("hide today")
    # leave the app inside the topic, like the steps that follow expect
    n = find(text="DIARY")
    if n:
        tap_xy(n["cx"], n["cy"])
        sleep(3)
        dismiss_intro()


step("seed and scroll", seed_and_scroll)
step("today", today_test)
step("calendar month", calendar_month_test)
step("cover and crop", cover_test)
step("move and copy", move_copy_test)
step("global search", global_search_test)
step("hide today card", hide_today_test)
step("settings", settings)
step("backup", backup_test)
step("backup content", backup_content_test)


def camera_last():
    """Back to the main screen -> topic -> new diary -> camera button (the emulator has no real camera app)."""
    for _ in range(3):
        key(4)
        sleep(1)
    dismiss_intro()
    launch_n = find(text="DIARY")
    if launch_n:
        tap_xy(launch_n["cx"], launch_n["cy"])
        sleep(3)
        dismiss_intro()
        tap(rid="But_diary_topbar_diary")
        sleep(2)
        camera_test()


step("camera", camera_last)

def scroll_to(rid, tries=6):
    for _ in range(tries):
        if find(rid=rid):
            return True
        adb("shell", "input", "swipe", "540", "1700", "540", "700", "300")
        sleep(1.2)
    return bool(find(rid=rid))


def cover_height():
    n = find(rid="RL_diary_info")
    return (n["b"][3] - n["b"][1]) if n else -1


def cover_photo_test():
    """A photo only for the cover (button of the cover), the cover folds while typing, the notebook sheet."""
    import sqlite3
    if not open_diary_topic():
        return
    tap(rid="But_diary_topbar_diary")
    sleep(3)
    dismiss_intro()
    show("coverphoto_new", full=True)
    log("   COVERPHOTO: cover button visible=%s, cover height=%d" % (bool(find(rid="IV_diary_cover_photo")), cover_height()))
    if pick_photo("portada", 1, opener="IV_diary_cover_photo"):
        sleep(2)
        show("coverphoto_chosen", full=True)
        bodies = [n for n in nodes() if n["rid"].endswith("SDV_diary_new_photo")]
        log("   COVERPHOTO: photos shown in the text after choosing the cover photo = %d (must be 0)" % len(bodies))
        log("   COVERPHOTO: cover height now=%d" % cover_height())
    else:
        log("   COVERPHOTO: could not choose a photo")
    # the cover folds while writing (the keyboard is open) and comes back when it closes
    big = cover_height()
    tap(rid="EDT_diary_title")
    type_text("Solo portada")
    sleep(1.5)
    show("coverphoto_keyboard_title", full=True)
    log("   COVERPHOTO: keyboard shown=%s, cover height with keyboard=%d (before %d)" % (keyboard_shown(), cover_height(), big))
    close_keyboard()
    sleep(1.5)
    log("   COVERPHOTO: cover height after closing the keyboard=%d" % cover_height())
    tap(rid="LL_diary_item_content")
    sleep(1)
    type_text("texto escrito sobre la hoja de prueba")
    sleep(1.5)
    show("coverphoto_keyboard_text", full=True)
    log("   COVERPHOTO: keyboard shown=%s, cover height while writing the text=%d" % (keyboard_shown(), cover_height()))
    close_keyboard()
    sleep(1.5)
    show("coverphoto_before_save", full=True)
    log("   COVERPHOTO: cover height after closing the keyboard=%d" % cover_height())
    if tap(rid="IV_diary_save"):
        sleep(4)
        show("coverphoto_saved")
    path = pull_db("%s/coverphoto" % OUT)
    if path:
        con = sqlite3.connect(path)
        for row in con.execute("select _id, diary_title, diary_thumbnail from diary_entry_v2 where diary_title = 'Solo portada'"):
            log("   COVERPHOTO DB entry: %r" % (row,))
        for row in con.execute("select diary_item_type, substr(diary_item_content,1,40), diary_item_area from diary_item_entry_v2 where item_ref_diary_id in (select _id from diary_entry_v2 where diary_title = 'Solo portada') order by diary_item_position"):
            log("   COVERPHOTO DB item: %r" % (row,))
        con.close()
    # the list: the date reads "Octubre 25" and the cover photo is the thumbnail
    tap(rid="But_diary_topbar_entries")
    sleep(3)
    show("coverphoto_entries", full=True)
    n = find(text="Solo portada")
    if n:
        tap_xy(n["cx"], n["cy"])
        sleep(4)
        show("coverphoto_viewer", full=True)
        log("   COVERPHOTO: photos shown in the text of the saved entry = %d (must be 0), cover height=%d" % (
            len([x for x in nodes() if x["rid"].endswith("SDV_diary_new_photo")]), cover_height()))
        close_viewer()
    alive("cover photo")
    # Settings -> notebook sheet on
    restart()
    if tap(rid="IV_main_setting") and (sleep(2) or True) and tap(rid="IV_main_setting_setting_page"):
        sleep(3)
        if scroll_to("SW_setting_paper"):
            show("paper_settings_off", full=True)
            tap(rid="SW_setting_paper")
            sleep(1.5)
            show("paper_settings_on", full=True)
            log("   PAPER: switch checked=%s" % (find(rid="SW_setting_paper") or {}).get("checked"))
        else:
            log("   PAPER: NO PAPER SWITCH IN SETTINGS")
            show("paper_no_switch", full=True)
    else:
        log("   PAPER: could not open the settings")
    # the entry on the sheet: reading, then writing
    if open_diary_topic():
        n = find(text="Solo portada")
        if n:
            tap_xy(n["cx"], n["cy"])
            sleep(4)
            show("paper_viewer", full=True)
            close_viewer()
        if long_press_entry("Solo portada"):
            show("paper_edit", full=True)
            tap(rid="LL_diary_item_content")
            sleep(1)
            type_text("y otra linea mas")
            sleep(1)
            show("paper_edit_typing", full=True)
            close_keyboard()
            key(4)
            sleep(2)
        alive("notebook sheet")
    # the new entry page on the sheet
    if open_diary_topic():
        tap(rid="But_diary_topbar_diary")
        sleep(3)
        show("paper_new_entry", full=True)


def pick_audio_from_phone(name):
    """Audio button -> 'From my phone' -> the system file window -> the file with this name."""
    close_keyboard()
    sleep(1)
    if not plus("Audio"):
        log("   FEATURES: no audio button")
        return False
    sleep(2)
    show("feat_audio_dialog", full=True)
    if not tap(rid="android:id/button3"):
        log("   FEATURES: no 'From my phone' button in the audio window")
        return False
    sleep(4)
    show("feat_audio_picker", full=True)
    n = find(text=name)
    if not n:
        # the window may open in 'Recent' without the file: open the list of places and choose Audio / Downloads
        for desc in ("Show roots", "Show drawer", "Open drawer"):
            if tap(desc=desc):
                break
        sleep(2)
        show("feat_audio_picker_roots", full=True)
        for place in ("Audio", "Downloads", "Download"):
            if tap(text=place, contains=False):
                sleep(3)
                break
        show("feat_audio_picker_place", full=True)
        n = find(text=name)
    if not n:
        log("   FEATURES: the audio file %r was not found in the file window" % name)
        key(4)
        return False
    tap_xy(n["cx"], n["cy"])
    sleep(5)
    show("feat_audio_added", full=True)
    return True


def features_test():
    """Audio file from the phone, dragging a photo, a link card, the notebook margin and holes, the full-screen
    entry window and the vibration switch."""
    import sqlite3
    audio_file = os.path.join(os.path.dirname(os.path.abspath(__file__)), "test-audio.m4a")
    for folder in ("Music", "Download"):
        adb("shell", "mkdir", "-p", "/sdcard/" + folder)
        subprocess.run(["adb", "push", audio_file, "/sdcard/%s/mi_prueba.m4a" % folder], capture_output=True)
        adb("shell", "am", "broadcast", "-a", "android.intent.action.MEDIA_SCANNER_SCAN_FILE",
            "-d", "file:///sdcard/%s/mi_prueba.m4a" % folder)
    sleep(3)
    if not open_diary_topic():
        return
    tap(rid="But_diary_topbar_diary")
    sleep(3)
    dismiss_intro()
    tap(rid="EDT_diary_title")
    type_text("Prueba funciones")
    close_keyboard()
    tap(rid="LL_diary_item_content")
    sleep(1)
    type_text("primera linea sobre la hoja")
    close_keyboard()
    sleep(1)
    show("feat_paper_text", full=True)

    # 1. two photos, then the first one is dragged under the second one
    pick_photo("feat_a", 2)
    pick_photo("feat_b", 1)
    sleep(1)
    photos = sorted([n for n in nodes() if n["rid"].endswith("SDV_diary_new_photo")], key=lambda n: n["cy"])
    log("   FEATURES: photos in the entry: %d at %s" % (len(photos), [(p["cx"], p["cy"]) for p in photos]))
    show("feat_before_drag", full=True)
    if len(photos) >= 2:
        a, b = photos[0], photos[1]
        # the 'draganddrop' command waits for the long press and then moves
        adb("shell", "input", "draganddrop", str(a["cx"]), str(a["cy"] + 60), str(b["cx"]), str(b["b"][3] - 20), "2500")
        sleep(3)
        show("feat_after_drag", full=True)
        after = sorted([n for n in nodes() if n["rid"].endswith("SDV_diary_new_photo")], key=lambda n: n["cy"])
        log("   FEATURES: photos after the drag: %s" % [(p["cx"], p["cy"]) for p in after])
        alive("dragging a photo")
    else:
        log("   FEATURES: could not try the drag (less than 2 photos on the screen)")

    # 2. a link with its preview (needs internet)
    close_keyboard()
    sleep(1)
    if plus("Link"):
        sleep(2)
        show("feat_link_dialog", full=True)
        type_text("https://es.wikipedia.org/wiki/Monterrey")
        tap(rid="android:id/button1")
        waited = 0
        while waited < 14 and not find(rid="TV_diary_link_description"):
            sleep(2)
            waited += 2
        sleep(3)
        for _ in range(3):
            adb("shell", "input", "swipe", "540", "1700", "540", "900", "300")
            sleep(1)
        show("feat_link_card", full=True)
        log("   FEATURES LINK: title=%r description=%r domain=%r image visible=%s" % (
            node_text("TV_diary_link_title"), (node_text("TV_diary_link_description") or "")[:60],
            node_text("TV_diary_link_domain"), bool(find(rid="SDV_diary_link_image"))))
    else:
        log("   FEATURES: no link button in the edit bar")

    # 3. an audio file of the phone
    if pick_audio_from_phone("mi_prueba.m4a"):
        for _ in range(3):
            adb("shell", "input", "swipe", "540", "1700", "540", "900", "300")
            sleep(1)
        log("   FEATURES AUDIO: texts under the waves = %s" % audio_times())
        plays = [n for n in nodes() if n["rid"].endswith("IV_diary_audio_play") and n["cy"] < 2180]
        if plays:
            tap_xy(plays[-1]["cx"], plays[-1]["cy"])
            for _ in range(3):
                sleep(2)
                log("   FEATURES AUDIO: playing -> %s %s" % (audio_times(), audio_messages()))
            show("feat_audio_playing", full=True)
            tap_xy(plays[-1]["cx"], plays[-1]["cy"])
            sleep(1)
    close_keyboard()
    sleep(1)
    show("feat_before_save", full=True)

    # 4. save (soft vibration) and look at what was saved
    if tap(rid="IV_diary_save"):
        sleep(4)
        show("feat_saved")
        log("   FEATURES VIBRATION: %r" % adb("shell", "dumpsys", "vibrator_manager").strip()[-700:])
    path = pull_db("%s/features" % OUT)
    if path:
        con = sqlite3.connect(path)
        for row in con.execute("select diary_item_type, substr(diary_item_content,1,70) from diary_item_entry_v2 where item_ref_diary_id in (select _id from diary_entry_v2 where diary_title = 'Prueba funciones') order by diary_item_position"):
            log("   FEATURES DB item: %r" % (row,))
        con.close()
    files = adb("shell", "find", "/sdcard/Android/data/" + PKG + "/files", "-name", "*.m4a*")
    log("   FEATURES: audio files kept inside the entries: %r" % files.strip())

    # 5. the entry window opens on the whole screen
    tap(rid="But_diary_topbar_entries")
    sleep(3)
    n = find(text="Prueba funciones")
    if n:
        tap_xy(n["cx"], n["cy"])
        sleep(4)
        show("feat_viewer", full=True)
        top = find(rid="RL_diary_info")
        log("   FEATURES VIEWER: the cover starts at y=%s (the status bar is about 63 px; before it started at about 200)" %
            (top["b"][1] if top else None))
        log("   FEATURES VIEWER: link card=%s audio=%s" % (bool(find(rid="TV_diary_link_title")), bool(find(rid="IV_diary_audio_play"))))
        sleep(3)
        show("feat_viewer_wave", full=True)
        play = find(rid="IV_diary_audio_play")
        if play:
            # the audio of the phone is played from the folder of the entry
            tap_xy(play["cx"], play["cy"])
            for _ in range(4):
                sleep(2)
                log("   FEATURES VIEWER AUDIO: playing -> %s %s" % (audio_times(), audio_messages()))
            show("feat_viewer_audio_playing", full=True)
            tap_xy(play["cx"], play["cy"])
            sleep(1)
        for _ in range(3):
            adb("shell", "input", "swipe", "540", "1700", "540", "700", "300")
            sleep(1)
        show("feat_viewer_bottom", full=True)
        alive("opening the entry")
        close_viewer()

    # 6. the vibration switch of the settings
    restart()
    if tap(rid="IV_main_setting"):
        sleep(2)
        if tap(rid="IV_main_setting_setting_page"):
            sleep(3)
            if scroll_to("SW_setting_vibration"):
                show("feat_settings_vibration", full=True)
                log("   FEATURES: vibration switch checked=%s" % (find(rid="SW_setting_vibration") or {}).get("checked"))
            else:
                log("   FEATURES: no vibration switch in the settings")


def dark_test():
    """Settings -> Look -> Dark, then the main screens are photographed in dark mode."""
    restart()
    if not tap(rid="IV_main_setting"):
        log("   dark: no settings button")
        return
    sleep(2)
    if not tap(rid="IV_main_setting_setting_page"):
        log("   dark: no settings page button")
        return
    sleep(3)
    show("dark_settings_before", full=True)
    if scroll_to("SP_setting_night"):
        show("dark_settings_night_spinner", full=True)
        tap(rid="SP_setting_night")
        sleep(1.5)
        show("dark_spinner_open", full=True)
        if not tap(text="Dark", contains=False):
            log("   dark: NO 'Dark' ITEM")
        sleep(4)
        show("dark_settings_after", full=True)
        log("   dark: night mode on the phone now = %s" % adb("shell", "cmd", "uimode", "night").strip())
        log("   dark: app configuration = %s" % [l for l in adb("shell", "dumpsys", "activity", "top").splitlines() if "uiMode" in l or "mUiMode" in l][:2])
    else:
        log("   dark: NO NIGHT SPINNER")
    if scroll_to("SW_setting_sound"):
        show("dark_settings_sound", full=True)
        log("   dark: sound switch checked=%s" % (find(rid="SW_setting_sound") or {}).get("checked"))
    # the main screen, the diary, an entry, the new entry page, the calendar
    key(4)
    sleep(2)
    dismiss_intro()
    sleep(1)
    show("dark_main", full=True)
    n = find(text="DIARY")
    if n:
        tap_xy(n["cx"], n["cy"])
        sleep(4)
        dismiss_intro()
        show("dark_entries", full=True)
        entry = find(rid="TV_entries_item_title")
        if entry:
            tap_xy(entry["cx"], entry["cy"])
            sleep(4)
            show("dark_viewer", full=True)
            close_viewer()
        adb("logcat", "-c")
        tap(rid="But_diary_topbar_calendar")
        sleep(3)
        show("dark_calendar", full=True)
        log("   dark: Sfx lines after the Calendar tab = %r" % adb("logcat", "-d", "-s", "Sfx:V").strip()[:400])
        # the month view of the calendar (the round arrow button switches to it)
        if tap(rid="FAB_calendar_change_mode"):
            sleep(3)
            show("dark_calendar_month", full=True)
            tap(rid="FAB_calendar_change_mode")
            sleep(2)
        else:
            log("   dark: no calendar mode button")
        tap(rid="But_diary_topbar_diary")
        sleep(3)
        show("dark_new_entry", full=True)
        log("   dark: Sfx lines after the Diary tab = %r" % adb("logcat", "-d", "-s", "Sfx:V").strip()[:400])
    alive("dark mode")
    sfx = adb("logcat", "-d", "-s", "Sfx:V").strip().splitlines()
    played = [l.split("played ")[1].split(" ")[0] for l in sfx if "played " in l]
    log("   dark: sounds played in this run = %d, kinds = %s" % (len(played), sorted(set(played))))
    log("   dark: Sfx problems in logcat: %r" % [l for l in sfx if " E " in l][:5])
step("cover-only photo and notebook sheet", cover_photo_test)
step("new features: audio from phone, drag, link, paper, full screen", features_test)
step("dark mode", dark_test)

def notes_db(label):
    """Types of rows, pinned / hidden of every entry (from the database)."""
    import sqlite3
    path = pull_db("%s/notes_%s" % (OUT, label))
    if not path:
        log("   NOTES %s: no database" % label)
        return []
    con = sqlite3.connect(path)
    rows = con.execute("select _id, diary_title, diary_ref_topic_id, ifnull(diary_pinned,0), ifnull(diary_hidden,0) "
                       "from diary_entry_v2 order by _id").fetchall()
    items = con.execute("select item_ref_diary_id, diary_item_type, substr(diary_item_content, 1, 120) "
                        "from diary_item_entry_v2 where diary_item_type in (6, 7)").fetchall()
    con.close()
    log("   NOTES %s: entries=%r" % (label, rows))
    log("   NOTES %s: video/table rows=%r" % (label, items))
    return rows, items


def notes_features_test():
    """Videos from the gallery, a table with its column widths, pinning and hiding entries, and the secret of
    Settings (10 taps on 'System')."""
    video = os.path.join(os.path.dirname(os.path.abspath(__file__)), "test-video.mp4")
    for folder in ("Movies", "Download", "DCIM/Camera"):
        adb("shell", "mkdir", "-p", "/sdcard/" + folder)
        subprocess.run(["adb", "push", video, "/sdcard/%s/mi_video.mp4" % folder], capture_output=True)
        adb("shell", "am", "broadcast", "-a", "android.intent.action.MEDIA_SCANNER_SCAN_FILE",
            "-d", "file:///sdcard/%s/mi_video.mp4" % folder)
    adb("shell", "content", "call", "--uri", "content://media", "--method", "scan_volume", "--arg", "external_primary")
    sleep(4)
    if not open_diary_topic():
        return
    tap(rid="But_diary_topbar_diary")
    sleep(3)
    dismiss_intro()
    tap(rid="EDT_diary_title")
    type_text("Prueba video y tabla")
    close_keyboard()
    tap(rid="LL_diary_item_content")
    sleep(1)
    type_text("antes del video")
    close_keyboard()

    # --- the video, with the button "photos and videos" of the gallery
    adb("logcat", "-c")
    if tap(rid="IV_diary_photo"):
        sleep(2)
        show("notes_photo_sheet", full=True)
        log("   NOTES: video button in the sheet = %s" % bool(find(rid="IV_diary_photo_select_a_video")))
        tap(rid="IV_diary_photo_select_a_photo")
        sleep(4)
        show("notes_gallery_photos_and_videos", full=True)
        for label in ("Files", "Documents", "Photos"):
            n = find(text=label, contains=False)
            if n:
                tap_xy(n["cx"], n["cy"])
                sleep(3)
                break
        n = find(text="Just once", contains=False)
        if n:
            tap_xy(n["cx"], n["cy"])
            sleep(3)
        show("notes_gallery_open", full=True)
        names = [x["text"] for x in nodes() if x["text"]]
        log("   NOTES: texts in the gallery window = %r" % names[:40])
        vids = [x for x in nodes() if x["desc"].startswith("Video")]
        log("   NOTES: videos in the gallery = %d" % len(vids))
        if vids:
            tap_xy(vids[0]["cx"], vids[0]["cy"])
            sleep(2)
            show("notes_gallery_video_chosen", full=True)
            for label in ("Add (", "Add", "Select", "Done"):
                m = find(text=label, contains=label == "Add (")
                if m:
                    tap_xy(m["cx"], m["cy"])
                    break
            n = None
        else:
            n = find(text="mi_video")
        if vids:
            pass
        elif not n:
            for desc in ("Show roots", "Show drawer", "Open drawer"):
                if tap(desc=desc):
                    break
            sleep(2)
            for place in ("Videos", "Downloads", "Download", "Movies"):
                if tap(text=place, contains=False):
                    sleep(3)
                    break
            show("notes_gallery_place", full=True)
            n = find(text="mi_video")
        if vids:
            pass
        elif n:
            tap_xy(n["cx"], n["cy"])
            sleep(2)
            for label in ("Select", "Add", "Done", "OPEN", "Open"):
                m = find(text=label, contains=False)
                if m:
                    tap_xy(m["cx"], m["cy"])
                    break
        else:
            thumbs = [x for x in nodes() if x["rid"].endswith("icon_thumbnail")]
            log("   NOTES: mi_video not found by name; thumbnails=%d" % len(thumbs))
            if thumbs:
                tap_xy(thumbs[0]["cx"], thumbs[0]["cy"])
                sleep(2)
                for label in ("Add (", "Add", "Select", "Done"):
                    m = find(text=label, contains=label == "Add (")
                    if m:
                        tap_xy(m["cx"], m["cy"])
                        break
            else:
                key(4)
        sleep(6)
        show("notes_video_added", full=True)
        log("   NOTES: video row in the entry = %s" % bool(find(rid="IV_diary_video_frame")))

    # --- the table (at the end of the entry)
    close_keyboard()
    if plus("Table"):
        sleep(2)
        show("notes_table_added", full=True)
        cells = [x for x in nodes() if x["cls"].endswith("EditText") and x["b"][1] > 300]
        log("   NOTES: edit boxes after the table = %d" % len(cells))
        if not scroll_to_text("Column widths"):
            log("   NOTES: no widths button")
        if tap(text="Column widths", contains=False):
            sleep(2)
            show("notes_table_widths", full=True)
            bars = [x for x in nodes() if x["cls"].endswith("SeekBar")]
            log("   NOTES: sliders in the widths window = %d" % len(bars))
            if bars:
                x1, y1, x2, y2 = bars[0]["b"]
                tap_xy(x1 + int((x2 - x1) * 0.7), (y1 + y2) // 2)
                sleep(1)
                show("notes_table_widths_changed", full=True)
            tap(text="OK", contains=False)
            sleep(2)
        if tap(text="+ Row", contains=False):
            sleep(1)
        show("notes_table_after", full=True)
    close_keyboard()
    tap(rid="IV_diary_save")
    sleep(5)
    show("notes_saved", full=True)
    rows, items = notes_db("after_save")
    log("   NOTES: saved video rows=%d table rows=%d" % (len([i for i in items if i[1] == 6]), len([i for i in items if i[1] == 7])))
    for i in items:
        if i[1] == 6:
            topic = [r for r in rows if r[0] == i[0]][0][2]
            ls = adb("shell", "ls", "-la", "/sdcard/Android/data/%s/files/diary/%s/%s/" % (PKG, topic, i[0]))
            log("   NOTES: files of the entry with the video = %r" % ls[:500])

    # --- reading it: the video and the table
    tap(rid="But_diary_topbar_entries")
    sleep(3)
    show("notes_list", full=True)
    n = find(text="Prueba video y tabla")
    if n:
        tap_xy(n["cx"], n["cy"])
        sleep(4)
        show("notes_viewer", full=True)
        adb("shell", "input", "swipe", "540", "1700", "540", "500", "400")
        sleep(2)
        show("notes_viewer_scrolled", full=True)
        frame = find(rid="IV_diary_video_frame")
        if frame:
            tap_xy(frame["cx"], frame["cy"])
            sleep(5)
            show("notes_video_player", full=True)
            log("   NOTES: player open = %s" % ("VideoPlayerActivity" in adb("shell", "dumpsys", "activity", "activities")[:200000]))
            key(4)
            sleep(2)
        # --- pin it
        if tap(rid="IV_diary_pin"):
            sleep(1.5)
            show("notes_pin_menu", full=True)
            tap(text="Pin at the top", contains=False)
            sleep(3)
        close_viewer()
        sleep(2)
        show("notes_list_pinned", full=True)

    # --- hide another entry
    others = [x for x in nodes() if x["rid"].endswith("TV_entries_item_title") and "Prueba video" not in x["text"]]
    hidden_title = None
    if others:
        hidden_title = others[0]["text"]
        tap_xy(others[0]["cx"], others[0]["cy"])
        sleep(4)
        if tap(rid="IV_diary_pin"):
            sleep(1.5)
            tap(text="Hide this entry", contains=False)
            sleep(3)
        close_viewer()
        sleep(2)
    show("notes_list_after_hide", full=True)
    log("   NOTES: hidden entry %r still in the list = %s" % (hidden_title, bool(hidden_title and find(text=hidden_title))))
    notes_db("after_pin_hide")

    # --- the secret: 10 taps on "System"
    restart()
    if tap(rid="IV_main_setting"):
        sleep(2)
        tap(rid="IV_main_setting_setting_page")
        sleep(3)
        if scroll_to("TV_setting_system_title", tries=10):
            t = find(rid="TV_setting_system_title")
            for _ in range(10):
                adb("shell", "input", "tap", str(t["cx"]), str(t["cy"]))
                sleep(0.25)
            sleep(0.5)
            show("notes_secret_toast", full=True)
        else:
            log("   NOTES: 'System' not found in Settings")
        key(4)
        sleep(2)
    key(4)
    sleep(1)
    n = find(text="DIARY")
    if n:
        tap_xy(n["cx"], n["cy"])
        sleep(3)
        dismiss_intro()
        tap(rid="But_diary_topbar_entries")
        sleep(2)
    show("notes_list_secret", full=True)
    log("   NOTES: hidden entry %r visible after the secret = %s" % (hidden_title, bool(hidden_title and find(text=hidden_title))))
    crash = adb("logcat", "-d", "-b", "crash").strip()
    log("   NOTES: crash buffer = %r" % crash[:800])
    alive("notes features")


def scroll_to_text(text, tries=5):
    for _ in range(tries):
        if find(text=text, contains=False):
            return True
        adb("shell", "input", "swipe", "540", "1500", "540", "900", "300")
        sleep(1)
    return bool(find(text=text, contains=False))

step("notes features", notes_features_test)


def gallery_test():
    """A gallery of photos: its design (1 big and 2 small), 5 photos (they make 2 galleries), saved and read."""
    import sqlite3
    here = os.path.join(os.path.dirname(os.path.abspath(__file__)), "gallery")
    adb("shell", "mkdir", "-p", "/sdcard/Pictures")
    for i in range(5):
        name = "foto_%d.jpg" % (i + 1)
        subprocess.run(["adb", "push", os.path.join(here, name), "/sdcard/Pictures/" + name], capture_output=True)
        adb("shell", "am", "broadcast", "-a", "android.intent.action.MEDIA_SCANNER_SCAN_FILE",
            "-d", "file:///sdcard/Pictures/" + name)
    adb("shell", "content", "call", "--uri", "content://media", "--method", "scan_volume", "--arg", "external_primary")
    sleep(4)
    if not open_diary_topic():
        return
    tap(rid="But_diary_topbar_diary")
    sleep(3)
    dismiss_intro()
    tap(rid="EDT_diary_title")
    type_text("Prueba galeria")
    close_keyboard()
    tap(rid="LL_diary_item_content")
    sleep(1)
    type_text("mis fotos")
    close_keyboard()
    if not tap(rid="IV_diary_photo"):
        return
    sleep(2)
    show("gallery_sheet", full=True)
    tap(rid="IV_diary_photo_gallery")
    sleep(2)
    show("gallery_choose_layout", full=True)
    tap(text="1 big and 4 small", contains=True)
    sleep(4)
    photos = [x for x in nodes() if x["desc"].startswith("Photo")]
    log("   GALLERY: photos in the picker = %d" % len(photos))
    for x in photos[:5]:
        tap_xy(x["cx"], x["cy"])
        sleep(0.6)
    show("gallery_picker_chosen", full=True)
    m = find(text="Add (", contains=True) or find(text="Add", contains=False)
    if m:
        tap_xy(m["cx"], m["cy"])
    sleep(8)
    show("gallery_added", full=True)
    adb("shell", "input", "swipe", "540", "1700", "540", "700", "400")
    sleep(1.5)
    show("gallery_added_scrolled", full=True)
    tap(rid="IV_diary_save")
    sleep(5)
    path = pull_db("%s/gallery_db" % OUT)
    if path:
        con = sqlite3.connect(path)
        rows = con.execute("select item_ref_diary_id, diary_item_type, diary_item_content from diary_item_entry_v2 "
                           "where diary_item_type = 8").fetchall()
        con.close()
        log("   GALLERY: saved galleries = %r" % rows)
    tap(rid="But_diary_topbar_entries")
    sleep(3)
    show("gallery_list", full=True)
    n = find(text="Prueba galeria")
    if n:
        tap_xy(n["cx"], n["cy"])
        sleep(4)
        adb("shell", "input", "swipe", "540", "1700", "540", "600", "400")
        sleep(2)
        show("gallery_viewer", full=True)
        cells = [x for x in nodes() if x["desc"].startswith("Photo") and "gallery" in x["desc"]]
        log("   GALLERY: photos seen while reading = %d" % len(cells))
        if cells:
            tap_xy(cells[0]["cx"], cells[0]["cy"])
            sleep(3)
            show("gallery_photo_big", full=True)
            key(4)
            sleep(2)
        close_viewer()
    crash = adb("logcat", "-d", "-b", "crash").strip()
    log("   GALLERY: crash buffer = %r" % crash[:800])
    alive("gallery")

step("gallery", gallery_test)

def esoteric_test():
    """The Esoteric theme: the DIARY category is set to Esoteric in the database, then photographed."""
    import sqlite3
    restart()
    adb("shell", "am", "force-stop", PKG)
    sleep(2)
    path = pull_db("%s/eso" % OUT)
    if not path:
        log("   eso: could not copy the database")
        return
    con = sqlite3.connect(path)
    topic = con.execute("select _id from topic_entry where topic_type = 1 order by _id limit 1").fetchone()
    con.execute("update topic_entry set topic_theme = 2 where _id = ?", (topic[0],))
    con.commit()
    con.execute("pragma wal_checkpoint(truncate)")
    con.execute("pragma journal_mode=delete")
    con.commit()
    con.close()
    adb("shell", "run-as", PKG, "rm", "-f", "databases/mydiary.db-wal", "databases/mydiary.db-shm")
    with open(path, "rb") as f:
        subprocess.run(["adb", "shell", "run-as %s sh -c 'cat > databases/mydiary.db'" % PKG], stdin=f, capture_output=True, text=True)
    size = adb("shell", "wm", "size").strip().split()[-1]
    sw, sh = [int(v) for v in size.split("x")]
    dens = int(adb("shell", "wm", "density").strip().split()[-1]) / 160.0
    log("   eso: screen %dx%d density %.2f, theme set on topic %s" % (sw, sh, dens, topic[0]))
    restart()
    n = find(text="DIARY")
    if not n:
        show("eso_no_diary", full=True)
        return
    tap_xy(n["cx"], n["cy"])
    sleep(3)
    dismiss_intro()
    show("eso_entries", full=True)
    entry = find(rid="TV_entries_item_title")
    if entry:
        tap_xy(entry["cx"], entry["cy"])
        sleep(3)
        show("eso_viewer", full=True)
        adb("shell", "input", "swipe", str(sw // 2), str(int(sh * 0.75)), str(sw // 2), str(int(sh * 0.3)), "500")
        sleep(1)
        show("eso_viewer_scrolled")
        close_viewer()
    tap(rid="But_diary_topbar_calendar")
    sleep(2.5)
    show("eso_calendar")
    tap(rid="But_diary_topbar_diary")
    sleep(3)
    show("eso_new_entry", full=True)
    crash = adb("logcat", "-d", "-b", "crash").strip()
    log("   eso: crash buffer = %r" % crash[:800])
    alive("esoteric theme")


def notebooks_shortcut_test():
    """The main screen with notebooks (header with the banner and the counts), the "..." menu of a notebook,
    and a shortcut: an entry of DIARY is also shown in another diary."""
    import sqlite3
    restart()
    show("nb_main", full=True)
    n = find(rid="TV_main_profile_count")
    log("   nb: header count = %r" % (n["text"] if n else None))
    titles = [x["text"] for x in nodes() if x["rid"].endswith("TV_topic_title")]
    log("   nb: notebooks = %s" % titles)
    adb("shell", "input", "swipe", "500", "1600", "500", "700", "500")
    sleep(1)
    show("nb_main_scrolled")
    adb("shell", "input", "swipe", "500", "700", "500", "1600", "500")
    sleep(1)
    if tap(rid="IV_topic_menu"):
        sleep(1)
        show("nb_topic_menu")
        key(4)
        sleep(1)
    if not open_diary_topic():
        return
    entry = find(rid="TV_entries_item_title")
    if not entry:
        show("nb_no_entry", full=True)
        return
    # without the marks of the list (pinned, hidden, shortcut)
    entry_title = entry["text"].replace("\U0001F4CC", "").replace("\U0001F512", "").replace("\U0001F517", "").strip()
    tap_xy(entry["cx"], entry["cy"])
    sleep(3)
    if not tap(rid="IV_diary_move"):
        log("   nb: NO MOVE BUTTON")
        return
    sleep(1)
    show("nb_move_menu")
    if not tap_menu_item("Also show in"):
        return
    sleep(1)
    show("nb_shortcut_dialog", full=True)
    boxes = [x for x in nodes() if "CheckedTextView" in x["cls"]]
    log("   nb: choices = %s" % [b["text"] for b in boxes])
    if not boxes:
        return
    target = boxes[0]["text"]
    tap_xy(boxes[0]["cx"], boxes[0]["cy"])
    if len(boxes) > 1:
        tap_xy(boxes[1]["cx"], boxes[1]["cy"])
    sleep(0.5)
    show("nb_shortcut_checked")
    tap(text="OK")
    sleep(2)
    show("nb_shortcut_saved", full=True)
    alive("shortcut saved")
    close_viewer()
    path = pull_db("%s/nb" % OUT)
    if path:
        con = sqlite3.connect(path)
        log("   nb DB shortcuts: %s" % con.execute("select s.shortcut_diary_id, t.topic_name from diary_shortcut s join topic_entry t on t._id = s.shortcut_topic_id").fetchall())
        con.close()
    restart()
    show("nb_main_after", full=True)
    n = find(text=target)
    if not n:
        log("   nb: target notebook %r not found" % target)
        return
    tap_xy(n["cx"], n["cy"])
    sleep(3)
    dismiss_intro()
    tap(rid="But_diary_topbar_entries")
    sleep(2)
    show("nb_target_list", full=True)
    e = find(text=entry_title)
    if e:
        tap_xy(e["cx"], e["cy"])
        sleep(3)
        show("nb_target_viewer", full=True)
        alive("shortcut viewer")
        close_viewer()
    else:
        log("   nb: the entry %r is not in %r" % (entry_title, target))


def notebook_menu(title):
    """Opens the "..." of the notebook with this name on the main screen (the first one that has it)."""
    titles = [x for x in nodes() if x["rid"].endswith("TV_topic_title")]
    menus = [x for x in nodes() if x["rid"].endswith("IV_topic_menu")]
    for t in titles:
        if t["text"] == title:
            # the "..." of the same notebook: above the label, the nearest one
            # the "..." of the same notebook: above its label, the nearest one (same column)
            best = None
            for m in menus:
                if m["cy"] < t["cy"] and abs(m["cx"] - t["cx"]) < 300:
                    d = (t["cy"] - m["cy"]) + abs(m["cx"] - t["cx"])
                    if best is None or d < best[0]:
                        best = (d, m)
            best = best[1] if best else None
            if best:
                tap_xy(best["cx"], best["cy"])
                sleep(1)
                return True
    log("   folders: no menu for %r (titles %s)" % (title, [t["text"] for t in titles]))
    return False


def choose_gallery_picture(name, index=1):
    """In the chooser of the system: a picture of the phone (by its place in the grid)."""
    sleep(3)
    show("fa_chooser_%s" % name, full=True)
    for label in ("Files", "Documents", "Photos"):
        n = find(text=label, contains=False)
        if n:
            tap_xy(n["cx"], n["cy"])
            sleep(3)
            break
    n = find(text="Just once", contains=False)
    if n:
        tap_xy(n["cx"], n["cy"])
        sleep(3)
    show("fa_picker_%s" % name, full=True)
    thumbs = [n for n in nodes() if n["rid"].endswith("icon_thumbnail")]
    log("   folders: picker thumbnails: %d" % len(thumbs))
    if not thumbs:
        key(4)
        return False
    pick = thumbs[min(index, len(thumbs) - 1)]
    tap_xy(pick["cx"], pick["cy"])
    sleep(2)
    for label in ("Add (", "Add", "Select", "Done"):
        n = find(text=label, contains=label == "Add (")
        if n:
            tap_xy(n["cx"], n["cy"])
            break
    sleep(4)
    show("fa_crop_%s" % name, full=True)
    crop_confirm()
    sleep(4)
    return True


def folders_art_test():
    """A category inside another one (the row under it), a photo of the gallery for the cover and a banner."""
    restart()
    show("fa_start", full=True)
    if notebook_menu("Otro diario"):
        show("fa_menu", full=True)
        if tap_menu_item("Put inside another"):
            sleep(1)
            show("fa_folder_dialog", full=True)
            tap(text="DIARY")
            sleep(2)
    show("fa_main_folder", full=True)
    badge = find(rid="TV_topic_folder_badge")
    log("   folders: badge = %r, Otro diario on main = %s" % (badge["text"] if badge else None,
                                                             bool(find(text="Otro diario"))))
    # inside DIARY: the row with the categories inside it
    n = find(text="DIARY")
    if n:
        tap_xy(n["cx"], n["cy"])
        sleep(3)
        dismiss_intro()
        tap(rid="But_diary_topbar_entries")
        sleep(2)
        show("fa_diary_row", full=True)
        row_titles = [x["text"] for x in nodes() if x["rid"].endswith("TV_topic_title")]
        log("   folders: row in DIARY = %s" % row_titles)
        mm = find(rid="IV_topic_menu")
        if mm:
            tap_xy(mm["cx"], mm["cy"])
            sleep(1)
            show("fa_row_menu", full=True)
            key(4)
            sleep(1)
        m = find(text="Otro diario")
        if m:
            tap_xy(m["cx"], m["cy"])
            sleep(3)
            dismiss_intro()
            show("fa_sub_opened", full=True)
            alive("subcategory opened")
            key(4)
            sleep(2)
        tap(rid="But_diary_topbar_calendar")
        sleep(2)
        show("fa_diary_calendar_no_row")
        key(4)
        sleep(2)
    alive("folder")
    # the cover of DIARY
    if notebook_menu("DIARY"):
        show("fa_menu_diary", full=True)
        if tap_menu_item("Choose cover photo"):
            choose_gallery_picture("cover", 1)
    show("fa_main_cover", full=True)
    alive("cover")
    # the banner of DIARY
    if notebook_menu("DIARY") and tap_menu_item("Choose banner"):
        choose_gallery_picture("banner", 2)
    show("fa_main_banner", full=True)
    alive("banner")
    # the files in the folder of the category
    out = adb("shell", "ls", "-la", "/sdcard/Android/data/%s/files/diary/" % PKG)
    log("   folders: diary dirs:\n%s" % out)
    n = find(text="DIARY")
    if n:
        tap_xy(n["cx"], n["cy"])
        sleep(3)
        dismiss_intro()
        show("fa_diary_banner", full=True)
        alive("diary with banner")
        key(4)
        sleep(2)
    # take it out again: from the "..." of DIARY, its categories inside
    restart()
    if notebook_menu("DIARY") and tap_menu_item("Categories inside"):
        sleep(1)
        show("fa_inside_dialog", full=True)
        tap(text="Otro diario")
        sleep(1)
        show("fa_inside_menu", full=True)
        if tap_menu_item("Take out"):
            sleep(2)
    show("fa_main_out", full=True)
    log("   folders: Otro diario back on main = %s" % bool(find(text="Otro diario")))


def book_test():
    """Read the entries like a notebook: one page standing, two pages on its side, turning the pages."""
    if not open_diary_topic():
        return
    if not tap(rid="IV_entries_book"):
        log("   book: NO BOOK BUTTON")
        show("book_no_button", full=True)
        return
    sleep(5)
    show("book_portrait", full=True)
    alive("book opened")
    tap_xy(900, 1300)
    sleep(2)
    show("book_portrait_next", full=True)
    tap_xy(900, 1300)
    sleep(2)
    show("book_portrait_next2")
    tap_xy(150, 1300)
    sleep(2)
    show("book_portrait_back")
    alive("book pages turned")
    # on its side
    log("   book: emu rotate -> %r" % adb("emu", "rotate"))
    sleep(5)
    size = adb("shell", "dumpsys", "window", "displays")
    log("   book: rotation lines: %s" % [l.strip() for l in size.splitlines() if "mCurrentRotation" in l or "cur=" in l][:3])
    show("book_landscape", full=True)
    alive("book landscape")
    tap_xy(1900, 560)
    sleep(2)
    show("book_landscape_next", full=True)
    tap_xy(1900, 560)
    sleep(2)
    show("book_landscape_next2")
    tap_xy(450, 560)
    sleep(2)
    show("book_landscape_back")
    alive("book landscape turned")
    # several quick taps: several pages
    before = [x["text"] for x in nodes() if "page" in x["text"] or "p\u00e1gina" in x["text"]]
    for _ in range(3):
        adb("shell", "input", "tap", "450", "560")
    sleep(5)
    after = [x["text"] for x in nodes() if "page" in x["text"] or "p\u00e1gina" in x["text"]]
    log("   book: quick taps: %s -> %s" % (before, after))
    show("book_landscape_quick_taps")
    alive("book quick taps")
    for _ in range(3):
        adb("emu", "rotate")
        sleep(1)
    sleep(4)
    show("book_rotated_back")
    key(4)
    sleep(2)
    # from an entry: the book opens on that entry
    entry = find(rid="TV_entries_item_title")
    if entry:
        tap_xy(entry["cx"], entry["cy"])
        sleep(3)
        if tap(rid="IV_diary_book"):
            sleep(5)
            show("book_from_entry", full=True)
            alive("book from entry")
            key(4)
            sleep(2)
        else:
            log("   book: no book button in the entry")


def real_notebook_test():
    """Like a real notebook: the letter of the settings, the free highlighter, a post-it, a photo stuck small and
    crooked; then read in the book (and a photo opened big from the book)."""
    # the letter of the entries
    restart()
    if tap(rid="IV_main_setting") and (sleep(2) or True) and tap(rid="IV_main_setting_setting_page"):
        sleep(3)
        if scroll_to("TV_setting_font"):
            tap(rid="TV_setting_font")
            sleep(2)
            show("font_dialog", full=True)
            tap(text="Patrick Hand")
            sleep(1)
            show("font_chosen", full=True)
        key(4)
        sleep(2)
    restart()
    if not open_diary_topic():
        return
    tap(rid="But_diary_topbar_diary")
    sleep(2)
    tap(rid="EDT_diary_title")
    # a long title: it must be seen whole, never cut with "..."
    type_text("Hoja real con un titulo muy largo que antes se cortaba con puntos suspensivos")
    tap(rid="LL_diary_item_content")
    sleep(1)
    type_text("marcatextos amarillo sobre esto")
    n = find(text="marcatextos amarillo")
    if n:
        x = n["b"][0] + 60
        adb("shell", "input", "swipe", str(x), str(n["cy"]), str(x), str(n["cy"]), "900")
        sleep(1)
    close_keyboard()
    sleep(1)
    show("real_edit_bar", full=True)
    # holding the highlighter: the selected text gets a color
    mk = find(rid="IV_diary_marker")
    if mk:
        adb("shell", "input", "swipe", str(mk["cx"]), str(mk["cy"]), str(mk["cx"]), str(mk["cy"]), "900")
        sleep(1)
        show("real_marker_menu", full=True)
        tap(text="Yellow")
        sleep(1)
    show("real_highlighted")
    # the free highlighter: with the finger
    if tap(rid="IV_diary_marker"):
        sleep(1)
        show("ink_bar", full=True)
        n = find(text="amarillo sobre esto") or find(text="marcatextos")
        y = n["cy"] if n else 1500
        adb("shell", "input", "swipe", "150", str(y), "800", str(y + 10), "800")
        sleep(1)
        if tap(desc="Pink"):
            sleep(1)
        adb("shell", "input", "swipe", "150", str(y + 120), "700", str(y + 100), "600")
        sleep(1)
        show("ink_strokes", full=True)
        tap(text="Done")
        sleep(1)
        show("ink_done", full=True)
    alive("free highlighter")
    if plus("Post-it"):
        sleep(1)
        type_text("No olvidar el pastel")
        close_keyboard()
        sleep(1)
        show("real_postit", full=True)
        adb("shell", "input", "swipe", "500", "1500", "500", "1000", "400")
        sleep(1)
        tap(text="Side")
        sleep(1)
        tap(desc="Change color")
        sleep(1)
        show("real_postit_side_color", full=True)
    alive("post-it")
    if pick_photo("real", 1):
        if tap(rid="IV_diary_photo_place"):
            sleep(1)
            show("real_place_dialog", full=True)
            for label in ("Small", "Right", "A bit crooked"):
                m = find(text=label, contains=False)
                if m:
                    tap_xy(m["cx"], m["cy"])
                    sleep(1)
            show("real_place_chosen", full=True)
            tap(rid="android:id/button1")
            sleep(1)
        show("real_photo_placed", full=True)
    alive("photo placed")
    tap(rid="IV_diary_save")
    sleep(4)
    show("real_saved", full=True)
    path = pull_db("%s/real" % OUT)
    if path:
        import sqlite3
        con = sqlite3.connect(path)
        rows = con.execute("select i.diary_item_type, substr(i.diary_item_content, 1, 80), i.diary_item_area from diary_item_entry_v2 i join diary_entry_v2 d on d._id = i.item_ref_diary_id where d.diary_title like 'Hoja real%' order by i.diary_item_position").fetchall()
        log("   real DB rows: %r" % [(t, c[:60] if c else c, a) for t, c, a in rows])
        con.close()
    entry = find(text="Hoja real")
    if entry:
        tap_xy(entry["cx"], entry["cy"])
        sleep(3)
        show("real_viewer", full=True)
        if tap(rid="IV_diary_book"):
            sleep(5)
            show("real_book", full=True)
            alive("real book")
            # a tap on the photo of the page: it opens big
            tap_xy(744, 1320)
            sleep(3)
            show("real_book_photo_big", full=True)
            log("   book photo tap: %s" % adb("shell", "dumpsys", "activity", "activities").count("PhotoDetailViewerActivity"))
            key(4)
            sleep(2)
            key(4)
            sleep(2)
        close_viewer()


step("notebooks and shortcut", notebooks_shortcut_test)
step("real notebook", real_notebook_test)
step("book reader", book_test)
step("folders, cover and banner", folders_art_test)
step("esoteric theme", esoteric_test)
log("== done")
