import os
import sys
import re
import shutil
import threading
import base64
import io
import subprocess
import tempfile
import time
import hashlib
import json
import struct
import zlib
import xml.etree.ElementTree as ET
from datetime import datetime, timedelta
from pathlib import Path
if sys.platform == "win32":
    _SUBPROCESS_FLAGS = subprocess.CREATE_NO_WINDOW
    _SUBPROCESS_STARTUPINFO = subprocess.STARTUPINFO()
    _SUBPROCESS_STARTUPINFO.dwFlags |= subprocess.STARTF_USESHOWWINDOW
    _SUBPROCESS_STARTUPINFO.wShowWindow = subprocess.SW_HIDE
else:
    _SUBPROCESS_FLAGS = 0
    _SUBPROCESS_STARTUPINFO = None
# ─────────────────────────────────────────────
# NAMESPACE XML — metadati Sony NonRealTimeMeta
# (da leggi_metadati.py)
# ─────────────────────────────────────────────
NS = {"m": "urn:schemas-professionalDisc:nonRealTimeMeta:ver.2.20"}

# Percorsi standard sulle schede Sony (da import_clip.py)
SONY_CLIP_DIR = Path("PRIVATE") / "M4ROOT" / "CLIP"
SONY_SUB_DIR = Path("PRIVATE") / "M4ROOT" / "SUB"
SONY_AVCHD_DIR = Path("AVCHD") / "BDMV" / "STREAM"

DJI_DCIM_DIR = Path("DCIM") / "DJI_001"
DJI_VIDEO_EXT = (".mp4", ".lrf", ".srt", ".osv")
DJI_FOTO_EXT = (".jpg", ".jpeg", ".dng")

# Osmo 360: stesso percorso DCIM\DJI_001 del Mini 4 Pro, ma il video
# panoramico è .OSV (con .LRF abbinato come proxy) e può avere una
# registrazione audio .WAV separata nella stessa cartella, che va tenuta
# distinta e finisce in una sottocartella "audio 360" dedicata (non mischiata
# col video, a differenza del Mini 4 Pro dove non è previsto alcun .wav qui).
DJI_OSMO360_AUDIO_EXT = (".wav",)

# Trasmettitori DJI Mic (Mini 2S ecc.): a differenza delle DJI "video", non
# hanno un percorso fisso DCIM\DJI_001 — la cartella delle registrazioni
# interne varia nome/struttura a seconda del firmware (es. TX_MIC001_<data>_
# <ora>), quindi vengono riconosciuti/scansionati in modo ricorsivo su tutto
# il drive, cercando file audio.
DJI_MIC_AUDIO_EXT = (".wav",)

# Modelli selezionabili per la sottocartella dentro footage/, in base alla sorgente
IMP_MODEL_OPTIONS = {
    "sony": ["FX30", "A6700"],
    "dji": ["MINI 4 PRO", "MIC MINI 2S", "OSMO 360"],
}

INVALID_FOLDER_CHARS = '\\/:*?"<>|'

APP_VERSION = "V7.3.1"

CHANGELOG_FILE = "mdo_changelog.json"

# Cronologia versioni mostrata nella finestra Changelog (bottone discreto
# accanto al logo, in alto). La versione più recente va in cima.
# Questo è solo il contenuto INIZIALE: alla prima apertura dell'app viene
# scritto in un file esterno (mdo_changelog.json, accanto all'exe/allo
# script — vedi load_changelog/_app_config_dir) che si può poi modificare
# a mano senza dover ricompilare/ridistribuire il programma.
CHANGELOG = [
    ("V7.3.1", ["Debug: copie atomiche, collisioni protette, backup verificato, proxy mancanti e gestione arresto."]),
    ("V7.3", [
        "AUTOMATICO: le note sui microfoni ora si scrivono (o si incollano) "
        "PRIMA di avviare, in una piccola casella \"Note microfoni\" sopra il "
        "bottone AVVIA. Una volta avviato il programma fa tutto da solo: a fine "
        "sessione, se sono stati rilevati microfoni e la casella contiene del "
        "testo, salva audio/note_microfoni.txt e smista i file audio senza "
        "chiedere niente (la finestra \"Note microfoni\" di fine sessione non "
        "esiste più). Se la casella è vuota lo smistamento dei microfoni viene "
        "saltato e il log lo segnala; se il checkbox di smistamento è spento "
        "le note vengono solo salvate.",
        "PATCH 4CH resa a prova di errore: il modello di camera non decide più "
        "da solo. Ogni clip viene patchata SOLO se l'originale ha davvero più di "
        "2 canali audio (letti con ffprobe), qualunque sia la camera (FX30, "
        "A6700, non riconosciuta). Clip a 2 canali, senza audio o non leggibili: "
        "proxy lasciato com'è. Corretto anche un caso pericoloso: una clip FX30 "
        "a 2 canali poteva essere ripatchata, e senza audio leggibile il proxy "
        "veniva rifatto senza audio. Dopo ogni patch il proxy nuovo viene "
        "verificato (stesso numero di canali dell'originale): se non torna, "
        "viene scartato e rimesso il proxy di prima. DJI (drone, Osmo 360, mic) "
        "resta sempre escluso.",
        "AUTOMATICO: le schede Sony ora vengono riconosciute per modello, come i "
        "Mic: \"sembra: SONY FX30\" oppure \"sembra: SONY A6700\" (letto dall'XML "
        "o dal nome clip, istantaneo), non più solo \"SONY\".",
        "AUTOMATICO: le schede già importate non vengono più riconsiderate. A "
        "import riuscito (nessun errore, non interrotto) la scheda viene "
        "ricordata (volume + contenuto) e tolta dalla coda; se la lasci nel "
        "lettore mentre cambi le altre, non rientra in coda, non viene "
        "reimportata, non compare nella scelta date e nell'elenco dei drive "
        "rilevati è segnata \"✓ già importata\". Una scheda con clip nuove "
        "(contenuto diverso) torna considerata. Nuovo bottone \"Azzera schede "
        "già importate\" per dimenticarle e reimportarle di proposito.",
        "AUTOMATICO: barra di avanzamento ed ETA sono ora una COPIA esatta della "
        "scheda di riferimento che sta lavorando (IMPORTA durante la copia, "
        "ORDINA/PROXY durante smistamento e proxy): stessa barra, stesso stato, "
        "stessa stima. Prima la barra non veniva specchiata e AUTOMATICO "
        "sovrascriveva l'ETA con una sua stima sbagliata (e col proxy fisso "
        "scriveva anche una seconda ETA in conflitto).",
    ]),
    ("V7.2", [
        "FILTRO DATA: ora si possono selezionare PIÙ date insieme, utile quando "
        "le riprese di uno stesso evento passano la mezzanotte e le clip "
        "cambiano data. In IMPORTA il menu a tendina è sostituito dal bottone "
        "\"Scegli date...\" che apre una finestra con una casella per ogni data "
        "trovata sulla scheda/drive (più il bottone TUTTE LE DATE); in "
        "AUTOMATICO la finestra che si apre al click su AVVIA ha le stesse "
        "caselle. Il default resta la data più recente, e in AUTOMATICO "
        "chiudendo con la ✕ si continua sempre con l'ultima data. Il filtro "
        "vale per DJI (MINI 4 PRO, MIC MINI 2S, OSMO 360); SONY resta sempre "
        "scaricata per intero.",
    ]),
    ("V7.1", [
        "PATCH 4CH: ora vale SOLO per le clip FX30, l'unica camera che registra "
        "audio a 4 canali. Il drone DJI (MINI 4 PRO), la A6700, l'OSMO 360 e i "
        "microfoni non vengono più toccati — né in AUTOMATICO, né in ORDINA, né "
        "col bottone PATCH 4CH. La cartella viene riconosciuta come FX30 dal "
        "modello nei metadati XML, dal nome delle clip o dal nome della cartella "
        "modello; se la camera non è riconoscibile la patch parte solo per le "
        "clip il cui originale ha davvero più di 2 canali audio.",
        "BACKUP: se scegli come destinazione lo stesso percorso, una cartella "
        "dentro il lavoro, oppure lo stesso disco/HDD della cartella lavoro (o "
        "della scheda da cui hai importato), il programma non prova più a "
        "copiare: ti spiega cosa non va e riapre subito Sfoglia per scegliere un "
        "altro percorso o HDD (o annullare il backup). Vale sia per il backup "
        "finale di AUTOMATICO sia per la seconda destinazione (copia doppia) di "
        "IMPORTA.",
        "DJI MIC: il programma riconosce i drive dei trasmettitori e dice quale "
        "sembrano (\"sembra Mic 1\", \"sembra Mic 2\"...) leggendo il prefisso "
        "TX01/TX02... dei file .wav: nell'elenco \"Drive rilevati sul sistema\", "
        "quando aggiungi il drive in coda, in IMPORTA quando scegli la scheda e "
        "durante l'import a coppie. Se il drive sembra un Mic diverso da quello "
        "che stai per importare te lo segnala e chiede quale numero usare; in "
        "AUTOMATICO avvisa se due drive in coda sembrano lo stesso Mic.",
        "Changelog: le versioni nuove del programma ora vengono aggiunte da sole "
        "anche al file mdo_changelog.json già presente sul PC (prima restava "
        "l'elenco vecchio e le voci nuove non comparivano); le voci modificate a "
        "mano non vengono toccate.",
    ]),
    ("V6.4", [
        "IMPORTA/AUTOMATICO: SONY (FX30/A6700) va sempre scaricata per "
        "intero — il filtro data non viene più proposto per le schede SONY "
        "(né nella tendina di IMPORTA né nel popup di AUTOMATICO quando "
        "sono le uniche in coda). Il filtro data resta come prima solo per "
        "DJI (MINI 4 PRO, MIC MINI 2S, OSMO 360).",
        "CARTELLE PROGETTO → 3. Crea cartelle aggiuntive: le cartelle "
        "spuntate ora restano in memoria da un avvio all'altro (salvate in "
        "mdo_subfolder_prefs.json accanto all'app). progetto, musica ed "
        "export sono imprescindibili — sempre spuntate e bloccate — le "
        "altre (sfx, vfx, audio AI, logo) restano come le lasci.",
        "Riordinate le schede: AUTOMATICO è ora la Scheda 1 (era la 6), le "
        "altre scalano di una posizione (IMPORTA 2, CARTELLE PROGETTO 3, "
        "PROXY 4, COMPRESSIONE 5, METADATI 6) — nessuna funzione cambiata, "
        "solo l'ordine delle scheda in alto.",
    ]),
    ("V6.3", [
        "AUTOMATICO: corretto per davvero il bug dell'ETA durante la "
        "generazione proxy — lo specchio verso la scheda 6 c'era già ma non "
        "sempre restava visibile per tutta la durata; ora la generazione "
        "proxy calcola l'ETA sul proprio cronometro e lo scrive direttamente "
        "nella scheda AUTOMATICO ad ogni file, indipendentemente dallo "
        "specchio generale.",
        "AUTOMATICO: corretto un altro bug collegato — durante l'importazione "
        "delle schede (SONY/DJI) in AUTOMATICO l'ETA non partiva mai perché "
        "il cronometro del pannello IMPORTA non veniva avviato; ora anche "
        "l'ETA della fase di copia resta visibile in scheda 6.",
        "AUTOMATICO: corretto un bug più importante — le cartelle numerate "
        "\"1\", \"2\"... dentro footage/<modello> venivano create SEMPRE "
        "(anche scaricando una sola scheda per quella camera in coda), "
        "perché la modalità automatica passava sempre \"più schede\" "
        "all'importazione. Ora la cartella numerata si crea solo quando "
        "davvero ci sono 2+ schede della stessa camera in coda insieme, "
        "altrimenti i file vanno dritti in footage/<modello> (la continuità "
        "fra sessioni diverse, punto già gestito in V6.1, resta invariata).",
    ]),
    ("V6.2", [
        "AUTOMATICO: nuovo checkbox \"Crea i proxy mancanti\" (attivo di default) "
        "sopra il bottone AVVIA — se lo disattivi, la modalità automatica smista "
        "e patcha l'audio 4ch dove serve ma non genera più proxy da zero.",
        "AUTOMATICO: corretto un bug — l'ETA (tempo rimanente stimato) durante "
        "la generazione dei proxy non veniva specchiato nella scheda AUTOMATICO "
        "come già succedeva per log e stato; ora resta visibile restando sulla "
        "scheda 6 durante tutta la sessione.",
        "AUTOMATICO: nuovo checkbox \"Crea le cartelle progetto aggiuntive\" "
        "(attivo di default) — a fine sessione, prima della domanda sul backup, "
        "crea dentro la cartella lavoro (di fianco a footage) le sottocartelle "
        "spuntate in CARTELLE PROGETTO → 3. Crea cartelle aggiuntive (progetto, "
        "musica, export, sfx, vfx, audio AI, logo...). Il backup finale resta "
        "sull'intera cartella \"nome lavoro\".",
    ]),
    ("V6.1", [
        "IMPORTA/AUTOMATICO: gestita anche la continuazione tra sessioni "
        "diverse (non solo tra schede in coda insieme). Se importi una "
        "scheda \"unica\" (senza dichiarare \"più schede\") e footage/<modello> "
        "contiene già file di un import precedente senza sottocartelle "
        "numerate, e la nuova scheda è chiaramente la continuazione "
        "cronologica di quella già scaricata (stessa data, orario "
        "successivo), l'app sposta da sola i vecchi file in \"1\" e importa "
        "questa scheda in \"2\" — così le cartelle numerate compaiono solo "
        "quando servono davvero, anche se te ne accorgi il giorno dopo.",
    ]),
    ("V6.0", [
        "AUTOMATICO: nuovo bottone \"Lavoro esistente...\" accanto al nome lavoro "
        "(Sezione 1), identico a quello dell'IMPORTA, per scegliere una cartella "
        "già creata invece di riscriverne il nome.",
        "AUTOMATICO: quando più schede della stessa camera (es. due FX30, o due "
        "A6700) sono in coda insieme, ora vengono ordinate da sole in base "
        "all'orario delle riprese — la cartella \"1\" è sempre quella con i "
        "video più vecchi, indipendentemente dall'ordine in cui le schede sono "
        "state aggiunte alla coda.",
        "AUTOMATICO: nuova sezione \"Drive rilevati sul sistema\" — elenca le "
        "schede SD/drive USB collegati, con un bottone \"Aggiorna\" per "
        "aggiornare l'elenco se un drive non compare, \"Aggiungi alla coda\" "
        "per accodarlo senza dover sfogliare le cartelle a mano, ed \"Espelli "
        "selezionato\" per smontare in sicurezza un drive dal programma prima "
        "di scollegarlo.",
    ]),
    ("V5.1", [
        "Nuovo: Smistamento automatico microfoni. Legge il testo libero delle "
        "note (Chiesa/Ristorante/Dedica ecc., con il ruolo di ogni Mic per "
        "sezione) e rinomina i .wav dentro audio/Mic <n>/ raggruppandoli per "
        "sessioni consecutive (blocchi da 30 minuti dei DJI Mic Mini 2S), "
        "aggiungendo sezione, ruolo e contatore progressivo al nome file. "
        "Attivo di default (disattivabile) subito dopo l'import in AUTOMATICO "
        "(Tab 6); disponibile anche come pulsante manuale in CARTELLE PROGETTO "
        "(Tab 2, sezione 6) per rilanciarlo su un lavoro esistente.",
    ]),
    ("V5.0", [
        "Nuova scheda \"6. AUTOMATICO\": coda di drive aggiunti uno alla volta, "
        "riconoscimento automatico di SONY (modello letto dai metadati XML o, se "
        "mancano, dal nome delle clip), DJI MINI 4 PRO, DJI OSMO 360 e trasmettitori "
        "Mic (numero letto dal prefisso TX0N del nome file), con richiesta manuale "
        "solo per i drive non riconosciuti.",
        "Modalità automatica: dopo l'import smista da sola SONY/DJI e applica il "
        "PATCH 4CH dove servono già i proxy (cancellando Proxies_old solo dopo aver "
        "verificato i nuovi proxy patchati), genera i proxy mancanti a 1920x1080 "
        "H.264 16 Mbps, chiede le note sui microfoni a fine sessione se ne sono "
        "stati rilevati, e un backup finale opzionale su un'altra destinazione.",
        "IMPORTA: aggiunto il modello OSMO 360 dentro DJI (stessa cartella "
        "DCIM\\DJI_001 del Mini 4 Pro, riconosciuto dai file .osv); l'audio .wav "
        "abbinato finisce in footage/OSMO 360/audio 360, separato dal video.",
        "CARTELLE PROGETTO: nuovo tasto ORDINA che crea la cartella lavoro + le "
        "sottocartelle e smista in automatico tutto quello che trova in footage/, "
        "e nuovo bottone per selezionare direttamente una cartella lavoro già "
        "esistente invece di doverne riscrivere il nome.",
        "IMPORTA: il filtro data per drone/mic non è più un semplice sì/no "
        "sull'ultima data — ora mostra le date effettivamente trovate sulla "
        "scheda/drive e lascia scegliere quale importare (o tutte).",
    ]),
    ("V4.0", [
        "IMPORTA: aggiunto il modello MIC MINI 2S dentro DJI, con riconoscimento "
        "automatico del drive collegato (drone video vs trasmettitore mic).",
        "DJI Mic: le registrazioni vanno in una cartella audio dedicata (accanto "
        "a footage), con una sottocartella Mic 1, Mic 2... per ogni trasmettitore. "
        "Selezionando il modello Mic, la sezione \"2.\" chiede direttamente quanti "
        "trasmettitori importare; l'app li importa poi a coppie (max 2 alla volta, "
        "limite della custodia), mettendo in pausa tra una coppia e l'altra per "
        "lasciar cambiare i trasmettitori.",
        "DJI Mic: nella stessa sezione si può anche indicare da che numero di Mic "
        "partire — utile per recuperare un trasmettitore dimenticato in una "
        "sessione già chiusa senza rischiare di sovrascrivere le cartelle già "
        "importate.",
        "DJI Mic: riconoscimento del singolo trasmettitore tramite il seriale del "
        "volume, con nome salvato al primo utilizzo e richiamato automaticamente "
        "dalle volte successive.",
        "DJI (drone e mic): nuovo filtro \"solo ultima data\", attivo di default, "
        "che importa solo i file del giorno più recente trovato sulla scheda/drive.",
        "Nome lavoro: nuovo bottone \"Lavoro esistente...\" per scegliere una "
        "cartella già creata invece di riscriverne il nome a mano.",
        "IMPORTA: la cartella Video ora si crea solo se dichiari che il lavoro "
        "ha anche delle foto; altrimenti footage sta subito nella cartella del "
        "lavoro, senza livello Video intermedio.",
        "Corretto un bug: selezionando il modello Mic, i bottoni \"UNA SCHEDA / "
        "PIÙ SCHEDE\" sparivano e non ricomparivano più tornando a Sony o a un "
        "altro modello DJI (la sezione veniva spostata in fondo alla pagina "
        "invece di aggiornarsi al suo posto).",
        "Aggiunta questa pagina Changelog — ora caricata da un file esterno "
        "(mdo_changelog.json, accanto all'app) così si può aggiornare la "
        "cronologia senza dover ricompilare il programma.",
        "Icona dell'app: corretta la visualizzazione nella taskbar di Windows "
        "(prima, in alcuni casi, restava l'icona generica di documento).",
    ]),
    ("V3.0", [
        "IMPORTA: copia doppia su seconda destinazione (backup).",
        "Verifica checksum SHA-256 dopo la copia.",
        "Controllo spazio libero su tutte le destinazioni prima di iniziare l'import.",
        "Corretto il bug del patch audio 4ch che mappava una sola traccia audio "
        "invece di tutte quelle presenti nell'originale.",
        "METADATI: aggiunto supporto ai file SRT di telemetria DJI (ISO, "
        "otturatore, diaframma, GPS, altitudine) accanto agli XML Sony.",
    ]),
    ("V2.2", [
        "Restyling completo: finestra ridimensionabile con dimensione minima.",
        "Contenuto scrollabile per scheda (tutto resta raggiungibile anche a "
        "finestra ridotta).",
        "Look aggiornato in stile Premiere.",
        "Nuova scheda \"Cartelle progetto\".",
    ]),
]

# Nome del file, salvato accanto all'app, con la mappa {seriale volume: nome
# trasmettitore} per riconoscere automaticamente i TX del DJI Mic già visti.
TX_NAMES_CONFIG_FILE = "mdo_tx_names.json"
SUBFOLDER_PREFS_FILE = "mdo_subfolder_prefs.json"
def human_size(num_bytes):
    """Converte i byte in una stringa leggibile (es. 1.8 GB)."""
    size = float(num_bytes)
    for unit in ("B", "KB", "MB", "GB", "TB"):
        if size < 1024:
            return f"{size:.1f} {unit}"
        size /= 1024
    return f"{size:.1f} PB"


def file_sha256(path: Path, chunk_size: int = 8 * 1024 * 1024) -> str:
    """Calcola l'hash SHA-256 di un file leggendolo a blocchi (adatto anche a
    clip video di diversi GB). Usato per verificare che una copia sia
    identica bit-per-bit all'originale (stessa tecnica usata da ShotPut Pro,
    Hedge/OffShoot e Silverstack per l'ingest verificato)."""
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(chunk_size), b""):
            h.update(chunk)
    return h.hexdigest()


def verified_copy(src, dst, verify=True):
    """Never overwrite a different existing file; publish only a complete copy."""
    src, dst = Path(src), Path(dst)
    if dst.exists():
        if src.stat().st_size == dst.stat().st_size and file_sha256(src) == file_sha256(dst):
            return False
        raise FileExistsError(f"Collisione: {dst} (contenuto diverso, originale preservato)")
    fd, name = tempfile.mkstemp(prefix=".mdo-", suffix=".part", dir=dst.parent)
    os.close(fd)
    tmp = Path(name)
    try:
        shutil.copy2(src, tmp)
        if src.stat().st_size != tmp.stat().st_size or (verify and file_sha256(src) != file_sha256(tmp)):
            raise OSError("Verifica copia fallita")
        # Windows rename refuses an existing destination; POSIX link is atomic/no-clobber.
        if os.name == "nt":
            tmp.rename(dst)
        else:
            os.link(tmp, dst)
        return True
    finally:
        tmp.unlink(missing_ok=True)


def safe_move(src, dst):
    src, dst = Path(src), Path(dst)
    if dst.exists():
        raise FileExistsError(f"Destinazione già esistente: {dst}")
    return shutil.move(str(src), str(dst))


def find_ffprobe(ffmpeg):
    p = Path(ffmpeg)
    candidate = p.with_name("ffprobe" + p.suffix)
    return str(candidate) if candidate.is_file() else (shutil.which("ffprobe") or str(candidate))


def format_duration(seconds):
    """Formatta una durata in secondi in una stringa leggibile (es. '1h 12min', '8 min', '40 sec')."""
    seconds = max(int(round(seconds)), 0)
    h, rem = divmod(seconds, 3600)
    m, s = divmod(rem, 60)
    if h > 0:
        return f"{h}h {m}min"
    if m > 0:
        return f"{m} min"
    return f"{s} sec"


def glob_case_insensitive(folder: Path, ext: str):
    """Raccoglie file per estensione in modo case-insensitive e senza duplicati,
    compatibile con Windows e Mac/Linux."""
    ext_lower = ext.lower().lstrip(".")
    seen = set()
    results = []
    if not folder.exists():
        return results
    for f in folder.iterdir():
        if f.is_file() and f.suffix.lower() == f".{ext_lower}":
            if f.name.lower() not in seen:
                seen.add(f.name.lower())
                results.append(f)
    return results


def find_ffmpeg():
    """Cerca ffmpeg in ordine:
    1) nella cartella temporanea di estrazione di un build PyInstaller
       "onefile" (sys._MEIPASS) — è lì che finiscono i file bundlati dentro
       l'exe, NON accanto all'exe stesso;
    2) accanto all'exe compilato (o allo script, in sviluppo) — utile se
       ffmpeg.exe è un file esterno distribuito insieme al programma;
    3) nel PATH di sistema."""
    candidate_dirs = []
    if getattr(sys, "frozen", False):
        meipass = getattr(sys, "_MEIPASS", None)
        if meipass:
            candidate_dirs.append(Path(meipass))
        candidate_dirs.append(Path(sys.executable).parent)
    else:
        candidate_dirs.append(Path(__file__).parent)

    for d in candidate_dirs:
        for candidate in ("ffmpeg.exe", "ffmpeg"):
            local = d / candidate
            if local.exists():
                return str(local)

    import shutil as sh
    return sh.which("ffmpeg")


def _quick_sony_model_hint(drive_root: Path):
    """Modello di una scheda Sony per l'elenco \"sembra: ...\": 'SONY FX30',
    'SONY A6700', 'SONY <modello letto dall'XML>' oppure 'SONY' se non si
    riesce a dedurlo. Istantanea: guarda SOLO la cartella CLIP (un livello,
    niente scansioni ricorsive), un XML e i primi nomi clip."""
    xmls, clips = [], []
    try:
        with os.scandir(drive_root / SONY_CLIP_DIR) as it:
            for n, entry in enumerate(it):
                if n > 3000:
                    break
                low = entry.name.lower()
                if low.endswith(".xml") and not xmls:
                    xmls.append(Path(entry.path))
                elif low.endswith(".mp4") and len(clips) < 5:
                    clips.append(Path(entry.path))
                if xmls and len(clips) >= 5:
                    break
    except OSError:
        return "SONY"
    try:
        model = detect_sony_camera_model(xmls, clips)
    except Exception:
        model = None
    return f"SONY {model}" if model else "SONY"


def _quick_camera_hint(drive_root: Path):
    """Sbircia SOLO le cartelle note (PRIVATE\\M4ROOT\\CLIP per Sony,
    DCIM\\DJI_001 per DJI) per capire al volo che tipo di scheda è,
    anche quando non ha un'etichetta Windows. Deliberatamente NON usa
    rglob/scansioni ricorsive sull'intero drive (a differenza di
    detect_dji_drive_kind, che per i trasmettitori Mic scandisce tutto
    il disco): qui viene chiamata per OGNI drive rilevato, compresi
    dischi fissi esterni da svariati TB, quindi deve restare istantanea.
    Ritorna 'SONY FX30', 'SONY A6700' (o 'SONY' se il modello non si
    deduce), 'DJI MINI 4 PRO', 'DJI OSMO 360', 'DJI Mic — Mic N' o None. L'unica scansione ricorsiva è quella dei trasmettitori Mic
    (_quick_mic_hint) ed è volutamente limitata: solo drive piccoli, poca
    profondità, tempo massimo di 1 secondo."""
    try:
        if (drive_root / SONY_CLIP_DIR).exists():
            return _quick_sony_model_hint(drive_root)
        dji_dir = drive_root / DJI_DCIM_DIR
        if dji_dir.exists():
            for p in dji_dir.iterdir():
                if p.is_file() and p.suffix.lower() == ".osv":
                    return "DJI OSMO 360"
            return "DJI MINI 4 PRO"
    except OSError:
        pass
    return _quick_mic_hint(drive_root)


def list_removable_drives():
    """Ritorna una lista di (drive_letter, etichetta, hint_camera) per i
    drive rimovibili o esterni rilevati sul sistema (schede SD, lettori
    USB). hint_camera è il risultato di _quick_camera_hint (None se non
    riconosciuto — incluso il caso DJI Mic, non rilevabile senza uno scan
    ricorsivo). Esclude il disco di sistema C:\\. Su sistemi non Windows
    ritorna una lista vuota (l'utente può comunque usare "Sfoglia..." per
    aggiungere un drive)."""
    drives = []
    if sys.platform != "win32":
        return drives
    try:
        import ctypes
        kernel32 = ctypes.windll.kernel32
        DRIVE_REMOVABLE = 2
        DRIVE_FIXED = 3
        bitmask = kernel32.GetLogicalDrives()
        for i in range(26):
            if not (bitmask & (1 << i)):
                continue
            letter = f"{chr(65 + i)}:\\"
            if letter.upper() == "C:\\":
                continue
            try:
                drive_type = kernel32.GetDriveTypeW(ctypes.c_wchar_p(letter))
            except OSError:
                continue
            if drive_type not in (DRIVE_REMOVABLE, DRIVE_FIXED):
                continue
            label = ""
            try:
                name_buf = ctypes.create_unicode_buffer(261)
                kernel32.GetVolumeInformationW(ctypes.c_wchar_p(letter), name_buf,
                                                ctypes.sizeof(name_buf),
                                                None, None, None, None, 0)
                label = name_buf.value
            except OSError:
                pass
            hint = _quick_camera_hint(Path(letter))
            drives.append((letter, label or "(senza nome)", hint))
    except Exception:
        return []
    return drives


def eject_drive_windows(drive_letter: str):
    """Prova a espellere/smontare in sicurezza il drive indicato (es. 'E:\\').
    Ritorna (ok: bool, messaggio: str). Disponibile solo su Windows."""
    if sys.platform != "win32":
        return False, "L'espulsione sicura è disponibile solo su Windows."
    try:
        import ctypes
        from ctypes import wintypes
        letter = drive_letter.rstrip("\\/")
        path = f"\\\\.\\{letter}"
        GENERIC_READ = 0x80000000
        GENERIC_WRITE = 0x40000000
        FILE_SHARE_READ = 0x1
        FILE_SHARE_WRITE = 0x2
        OPEN_EXISTING = 3
        IOCTL_STORAGE_EJECT_MEDIA = 0x2D4808

        CreateFileW = ctypes.windll.kernel32.CreateFileW
        CreateFileW.restype = wintypes.HANDLE
        handle = CreateFileW(path, GENERIC_READ | GENERIC_WRITE,
                              FILE_SHARE_READ | FILE_SHARE_WRITE, None,
                              OPEN_EXISTING, 0, None)
        if not handle or handle == -1 or handle == 0xFFFFFFFF:
            return False, f"Impossibile aprire il drive {letter} (forse è in uso)."
        try:
            bytes_returned = wintypes.DWORD(0)
            ok = ctypes.windll.kernel32.DeviceIoControl(
                handle, IOCTL_STORAGE_EJECT_MEDIA, None, 0, None, 0,
                ctypes.byref(bytes_returned), None)
        finally:
            ctypes.windll.kernel32.CloseHandle(handle)
        if ok:
            return True, f"Drive {letter} espulso in sicurezza. Ora puoi scollegarlo."
        return False, f"Il sistema ha rifiutato l'espulsione di {letter} (forse è ancora in uso)."
    except Exception as exc:
        return False, f"Errore durante l'espulsione: {exc}"


def sanitize_job_name(name: str) -> str:
    """Ripulisce il nome lavoro dai caratteri non ammessi nei nomi di cartella."""
    cleaned = "".join("_" if c in INVALID_FOLDER_CHARS else c for c in name)
    return cleaned.strip().strip(".")


def next_card_number(footage_dir: Path) -> int:
    """Determina il prossimo numero di cartella scheda dentro 'footage' (1, 2, 3, ...)."""
    if not footage_dir.exists():
        return 1
    numbers = [int(e.name) for e in footage_dir.iterdir() if e.is_dir() and e.name.isdigit()]
    return max(numbers, default=0) + 1


def find_sony_files(sd_root: Path):
    """
    Cerca sulla scheda SD tutti i file Sony da importare.
    Ritorna un dizionario con le 4 categorie, ognuna una lista di Path.
    """
    result = {"clip": [], "xml": [], "sub": [], "avchd": []}

    clip_dir = sd_root / SONY_CLIP_DIR
    if clip_dir.exists():
        for p in sorted(clip_dir.iterdir()):
            if not p.is_file():
                continue
            if p.suffix.lower() == ".mp4":
                result["clip"].append(p)
            elif p.suffix.lower() == ".xml":
                result["xml"].append(p)

    sub_dir = sd_root / SONY_SUB_DIR
    if sub_dir.exists():
        for p in sorted(sub_dir.iterdir()):
            if p.is_file() and p.name.upper().endswith("S03.MP4"):
                result["sub"].append(p)

    avchd_dir = sd_root / SONY_AVCHD_DIR
    if avchd_dir.exists():
        for p in sorted(avchd_dir.iterdir()):
            if p.is_file() and p.suffix.lower() in (".mts", ".m2ts"):
                result["avchd"].append(p)

    return result


SONY_FOTO_EXT = (".jpg", ".jpeg", ".arw")


def find_sony_dcim_photos(sd_root: Path):
    """
    Cerca ricorsivamente dentro DCIM (se presente) sulla scheda SD le foto
    scattate con la fotocamera (.jpg/.jpeg e .arw raw). Alcune schede Sony,
    oltre ai video in PRIVATE\\M4ROOT, hanno anche una cartella DCIM con le foto.
    """
    photos = []
    dcim_dir = sd_root / "DCIM"
    if not dcim_dir.exists():
        return photos

    seen = set()
    for ext in SONY_FOTO_EXT:
        for p in dcim_dir.rglob(f"*{ext}"):
            if p.is_file() and p.name.lower() not in seen:
                seen.add(p.name.lower())
                photos.append(p)
        for p in dcim_dir.rglob(f"*{ext.upper()}"):
            if p.is_file() and p.name.lower() not in seen:
                seen.add(p.name.lower())
                photos.append(p)

    return sorted(photos)


def find_dji_files(sd_root: Path):
    """
    Cerca dentro DCIM\\DJI_001 sulla scheda/drive DJI tutti i file da importare.
    Ritorna un dizionario con:
      - "video": file .mp4, .lrf, .srt, .osv (quest'ultimo per l'Osmo 360)
      - "foto":  file .jpg/.jpeg, .dng
      - "audio": file .wav (Osmo 360 — audio separato dal video panoramico)
      - "altro": qualsiasi altro file trovato (non tocca la logica, ma non lo perde)
    """
    result = {"video": [], "foto": [], "audio": [], "altro": []}

    dji_dir = sd_root / DJI_DCIM_DIR
    if not dji_dir.exists():
        return result

    for p in sorted(dji_dir.iterdir()):
        if not p.is_file():
            continue
        ext = p.suffix.lower()
        if ext in DJI_VIDEO_EXT:
            result["video"].append(p)
        elif ext in DJI_FOTO_EXT:
            result["foto"].append(p)
        elif ext in DJI_OSMO360_AUDIO_EXT:
            result["audio"].append(p)
        else:
            result["altro"].append(p)

    return result


def find_dji_mic_files(sd_root: Path):
    """
    Cerca su tutto il drive del trasmettitore DJI Mic (Mini 2S ecc.) i file
    audio registrati internamente. A differenza delle DJI "video", il
    trasmettitore non ha un percorso fisso (la cartella con le registrazioni
    cambia nome/struttura a seconda del firmware, es. TX_MIC001_<data>_
    <ora>), quindi la ricerca è ricorsiva su tutto il drive.
    Ritorna un dizionario con:
      - "audio": file .wav trovati (in qualunque sottocartella)
    """
    result = {"audio": []}
    if not sd_root.exists():
        return result

    for p in sorted(sd_root.rglob("*")):
        if p.is_file() and p.suffix.lower() in DJI_MIC_AUDIO_EXT:
            result["audio"].append(p)

    return result


def detect_dji_drive_kind(sd_root: Path) -> str:
    """Determina se il drive/scheda collegato è un DJI 'video' (Mini 4 Pro
    ecc.), un Osmo 360 ('video_360' — stessa cartella DCIM\\DJI_001 del Mini
    4 Pro, ma riconoscibile dai file .osv), oppure un trasmettitore DJI Mic
    (memoria interna con registrazioni .wav sparse). Ritorna 'video',
    'video_360', 'mic' o None se non riconosciuto.
    Nota: il confronto sull'estensione è case-insensitive (via .suffix.lower()),
    non tramite pattern glob — su alcune schede/firmware le estensioni sono
    in maiuscolo (.WAV, .OSV) e un glob tipo "*.wav" le perderebbe."""
    if not sd_root.exists():
        return None
    dji_dir = sd_root / DJI_DCIM_DIR
    if dji_dir.exists():
        for p in dji_dir.iterdir():
            if p.is_file() and p.suffix.lower() == ".osv":
                return "video_360"
        return "video"
    try:
        for p in sd_root.rglob("*"):
            if p.is_file() and p.suffix.lower() == ".wav":
                return "mic"
    except OSError:
        pass
    return None


_MIC_NUM_RE = re.compile(r"^TX0*([0-9]+)", re.IGNORECASE)


def detect_sony_camera_model(xml_files, clip_files=None):
    """Prova a dedurre il modello camera (FX30/A6700) di una scheda Sony.
    Prima legge il campo m:Device/@modelName dal primo XML NRT trovato
    (es. 'ILME-FX30', 'ILCE-6700'). Se non c'è nessun XML leggibile (es.
    scheda solo AVCHD), usa come fallback il nome dei file clip: le clip
    vengono nominate col modello della camera all'inizio del nome
    (es. 'FX301234.MP4', 'A67000012.MP4'). Ritorna 'FX30'/'A6700' se
    riconosciuto, la stringa grezza del modello se letta dall'XML ma non
    mappata, o None se non è stato possibile dedurre nulla."""
    if xml_files:
        try:
            tree = ET.parse(xml_files[0])
            root = tree.getroot()
            device = trova_testo(root, "m:Device")
            if device is not None:
                raw = (device.get("modelName") or "").strip()
                if raw:
                    upper = raw.upper()
                    if "FX30" in upper:
                        return "FX30"
                    if "6700" in upper:
                        return "A6700"
                    return raw
        except (ET.ParseError, OSError):
            pass

    # Fallback senza XML: nome file che inizia col modello della camera.
    if clip_files:
        for f in clip_files:
            stem_upper = f.stem.upper()
            if stem_upper.startswith("FX30"):
                return "FX30"
            if stem_upper.startswith("A6700"):
                return "A6700"

    return None


def detect_mic_number_from_files(files):
    """Cerca nei nomi file (es. 'TX01_MIC020_20260913_110829_orig.WAV') il
    prefisso 'TX<numero>' a inizio nome — è quello il trasmettitore fisico
    (TX01 = Mic 1, TX02 = Mic 2, TX03 = Mic 3, TX04 = Mic 4...); il numero
    dopo 'MIC' nello stesso nome file è un altro identificativo interno e va
    ignorato. Ritorna il numero come intero, o None se nessun file combacia."""
    for f in files:
        m = _MIC_NUM_RE.match(f.name)
        if m:
            try:
                return int(m.group(1))
            except ValueError:
                pass
    return None


# Drive più grandi di questa soglia non vengono mai scansionati per capire se
# sono un trasmettitore Mic (nell'elenco "Drive rilevati"): una memoria interna
# di un TX è di pochi GB, un disco esterno da TB va escluso subito.
MIC_PROBE_MAX_BYTES = 64 * 1024 ** 3


def guess_mic_number_from_drive(drive):
    """Prova a capire quale trasmettitore è il drive ("sembra Mic 2") dal
    prefisso TX0N dei file .wav. Ritorna il numero (int) o None."""
    try:
        files = find_dji_mic_files(Path(drive))["audio"]
    except OSError:
        return None
    return detect_mic_number_from_files(files)


def _quick_mic_hint(drive_root, max_depth=4, max_seconds=1.0):
    """Riconoscimento rapido di un trasmettitore DJI Mic per l'elenco "Drive
    rilevati sul sistema". Volutamente limitato (drive piccoli, poca
    profondità, tempo massimo) perché viene chiamato per ogni drive collegato.
    Ritorna 'DJI Mic — Mic N' se trova un .wav con prefisso TX0N, altrimenti None."""
    try:
        if shutil.disk_usage(str(drive_root)).total > MIC_PROBE_MAX_BYTES:
            return None
    except OSError:
        return None
    deadline = time.time() + max_seconds
    base_depth = len(Path(drive_root).parts)
    try:
        for dirpath, dirnames, filenames in os.walk(str(drive_root)):
            if len(Path(dirpath).parts) - base_depth >= max_depth:
                dirnames[:] = []
            for name in filenames:
                if name.lower().endswith(".wav"):
                    m = _MIC_NUM_RE.match(name)
                    if m:
                        return f"DJI Mic — Mic {int(m.group(1))}"
            if time.time() > deadline:
                break
    except OSError:
        pass
    return None


# ═══════════════════════════════════════════════════════════════════
# PATCH 4CH — SOLO CLIP CON AUDIO REALMENTE A 4 CANALI
#
# La patch (rimuxa nel proxy TUTTE le tracce audio dell'originale) ha senso
# solo se l'originale ha davvero più di 2 canali audio. Il modello di camera
# NON decide mai da solo: l'unico criterio è il numero di canali letto da
# ffprobe, clip per clip (FX30, A6700 o camera non riconosciuta, è uguale).
# Restano escluse a priori solo le clip DJI (drone, Osmo 360, microfoni), che
# hanno già il loro proxy giusto.
# ═══════════════════════════════════════════════════════════════════
_PATCH_OTHER_DEVICE_MARKERS = ("MINI 4", "MINI4", "OSMO", "DJI")


def patch_4ch_verdict(folder, orig_files=None):
    """Decide se la PATCH 4CH può applicarsi a questa cartella. Ritorna
    (verdetto, motivo):
      True  → riconosciuta come FX30: candidata alla patch.
      False → riconosciuta come dispositivo DJI (drone, Osmo 360, mic):
              non si patcha mai.
      None  → altra camera Sony (es. A6700) o non riconoscibile.
    In ogni caso (True o None) la patch di una singola clip scatta SOLO se
    l'originale ha davvero più di 2 canali audio: lo decide il chiamante clip
    per clip con ffprobe, il verdetto non basta mai da solo.
    Segnali usati, in ordine: modello nei metadati XML Sony (in XML/ dopo lo
    smistamento, o ancora nella cartella) e nome delle clip; clip/cartelle DJI;
    nome della cartella modello (footage/<modello>[/<n>])."""
    folder = Path(folder)
    if orig_files is None:
        orig_files = [f for f in glob_case_insensitive(folder, "mp4")
                      if "_proxy" not in f.stem.lower()]

    xml_files = []
    for base in (folder / "XML", folder):
        try:
            xml_files.extend(glob_case_insensitive(base, "xml"))
        except OSError:
            pass
    model = detect_sony_camera_model(xml_files, orig_files)
    if model == "FX30":
        return True, "modello FX30 (da XML/nome clip)"
    if model:
        return None, f"modello {model}: decide il numero di canali di ogni clip"

    if any(f.stem.upper().startswith("DJI") for f in orig_files):
        return False, "clip DJI (drone/Osmo)"
    try:
        if (folder / "SRT").exists() or glob_case_insensitive(folder, "srt"):
            return False, "telemetria DJI (SRT) presente"
    except OSError:
        pass

    # Nome della cartella modello: la cartella stessa (footage/<modello>) o, se
    # numerata, quella sopra (footage/<modello>/<n>). Solo questi due livelli:
    # più in alto c'è il nome del lavoro, che potrebbe contenere di tutto.
    names = [folder.name.upper(), folder.parent.name.upper()]
    for nm in names:
        if "FX30" in nm:
            return True, f"cartella modello \"{nm}\""
    for nm in names:
        for marker in _PATCH_OTHER_DEVICE_MARKERS:
            if marker in nm:
                return False, f"cartella modello \"{nm}\""

    return None, "camera non riconosciuta"


def drive_signature(drive, kind):
    """Impronta del contenuto media di una scheda/drive (nome, dimensione e
    data di ogni file importabile), calcolata con gli stessi finder usati
    dall'importazione. Serve a riconoscere una scheda già importata anche se
    cambia la lettera dell'unità. Ritorna None se non c'è nulla o non si legge."""
    try:
        drive = Path(drive)
        if kind == "sony":
            found = find_sony_files(drive)
            files = found["clip"] + found["xml"] + found["sub"] + found["avchd"] + find_sony_dcim_photos(drive)
        elif kind in ("dji_video", "dji_360"):
            found = find_dji_files(drive)
            files = found["video"] + found["foto"] + found["audio"] + found["altro"]
        elif kind == "dji_mic":
            files = find_dji_mic_files(drive)["audio"]
        else:
            return None
    except OSError:
        return None
    items = []
    for f in files:
        try:
            st = f.stat()
            items.append(f"{f.name}|{st.st_size}|{int(st.st_mtime)}")
        except OSError:
            items.append(f"{f.name}|?|?")
    if not items:
        return None
    items.sort()
    return hashlib.sha1("\n".join(items).encode("utf-8", "replace")).hexdigest()


def probe_audio_channels(ffprobe, path):
    """Ritorna (n_tracce_audio, canali_totali) letti da ffprobe, oppure None
    se il file non è leggibile. Usata per la verifica finale della PATCH 4CH."""
    try:
        r = subprocess.run(
            [ffprobe, "-v", "quiet", "-select_streams", "a",
             "-show_entries", "stream=index,channels", "-of", "csv=p=0", str(path)],
            capture_output=True, text=True,
            creationflags=_SUBPROCESS_FLAGS, startupinfo=_SUBPROCESS_STARTUPINFO)
    except OSError:
        return None
    if r.returncode != 0:
        return None
    chans = []
    for line in r.stdout.strip().splitlines():
        parts = [x.strip() for x in line.split(",") if x.strip() != ""]
        if len(parts) >= 2:
            try:
                chans.append(int(parts[1]))
            except ValueError:
                chans.append(0)
    return len(chans), sum(chans)


# ═══════════════════════════════════════════════════════════════════
# CONTROLLO DESTINAZIONE DI BACKUP
#
# Prima di copiare qualsiasi backup si controlla che la destinazione abbia
# senso: non lo stesso percorso, non dentro il lavoro, non lo stesso disco
# (un backup sullo stesso HDD non protegge da nulla), non lo stesso disco
# della scheda da cui si è importato, e che ci si possa scrivere.
# ═══════════════════════════════════════════════════════════════════
BACKUP_ALLOW_SAME_DRIVE = False   # True = permette backup su un'altra cartella dello stesso disco


def _path_key(p):
    return os.path.normcase(os.path.realpath(str(p)))


def _nearest_existing(p):
    p = Path(p)
    while not p.exists() and p.parent != p:
        p = p.parent
    return p


def _volume_label(p):
    drive = os.path.splitdrive(os.path.abspath(str(p)))[0]
    return (drive + "\\") if drive else "questo disco"


def same_volume(a, b):
    """True se i due percorsi stanno sullo stesso disco/unità."""
    try:
        da = os.path.splitdrive(os.path.abspath(str(a)))[0].upper()
        db = os.path.splitdrive(os.path.abspath(str(b)))[0].upper()
        if da or db:                      # Windows: lettera unità o \\server\share
            return da == db
        return os.stat(_nearest_existing(a)).st_dev == os.stat(_nearest_existing(b)).st_dev
    except OSError:
        return False


def validate_backup_destination(work_dir, backup_root, origin_drives=()):
    """Controlla una destinazione di backup PRIMA di copiare. work_dir è la
    cartella lavoro da copiare (None se non ancora nota: si controllano solo
    le schede di origine); backup_root la cartella scelta; origin_drives i
    drive/schede da cui si è importato. Ritorna (True, "") oppure
    (False, motivo leggibile)."""
    backup_root = Path(backup_root)
    if not str(backup_root).strip() or str(backup_root) == ".":
        return False, "Non hai scelto nessuna destinazione."
    if not backup_root.is_dir():
        return False, ("La cartella scelta non esiste o non è raggiungibile "
                       "(il disco è collegato?).")

    if work_dir is not None:
        work_dir = Path(work_dir)
        src_key = _path_key(work_dir)
        root_key = _path_key(backup_root)
        dest_key = _path_key(backup_root / work_dir.name)

        def _is_inside(child, parent):
            try:
                return os.path.commonpath([child, parent]) == parent
            except ValueError:            # dischi diversi su Windows
                return False

        if root_key == src_key:
            return False, ("È la stessa cartella del lavoro: il backup verrebbe copiato "
                           "su sé stesso e non avresti nessuna copia in più.")
        if dest_key == src_key:
            return False, ("Il lavoro si trova già lì: il backup verrebbe copiato "
                           "sopra sé stesso e non avresti nessuna copia in più.")
        if _is_inside(root_key, src_key):
            return False, ("È dentro la cartella del lavoro: il backup verrebbe "
                           "copiato dentro sé stesso.")
        if not BACKUP_ALLOW_SAME_DRIVE and same_volume(work_dir, backup_root):
            return False, (f"È sullo stesso disco della cartella lavoro "
                           f"({_volume_label(work_dir)}): se il disco si rompe perdi "
                           f"originale e copia insieme, non sarebbe un vero backup.")

    for origin in origin_drives:
        if origin and same_volume(origin, backup_root):
            return False, (f"È sullo stesso disco/scheda da cui stai importando "
                           f"({_volume_label(origin)}).")

    try:
        with tempfile.NamedTemporaryFile(dir=str(backup_root), prefix=".mdo_test_"):
            pass
    except OSError as exc:
        return False, (f"Non riesco a scrivere in questa cartella ({exc}). "
                       f"Il disco è protetto da scrittura o pieno?")
    return True, ""


def next_mic_number(audio_dir: Path) -> int:
    """Come next_card_number, ma per le cartelle 'Mic <n>' dentro audio/ —
    usato come fallback quando il numero non si riesce a dedurre dal nome
    dei file."""
    if not audio_dir.exists():
        return 1
    numbers = []
    for e in audio_dir.iterdir():
        if e.is_dir() and e.name.lower().startswith("mic "):
            suffix = e.name[4:].strip()
            if suffix.isdigit():
                numbers.append(int(suffix))
    return max(numbers, default=0) + 1


# ═══════════════════════════════════════════════════════════════════
# SMISTAMENTO AUTOMATICO MICROFONI
#
# Legge il testo libero delle note (di solito incollato dalle Note del
# telefono) che descrive, per ogni "sezione" dell'evento (Chiesa,
# Ristorante, Dedica sposo per la sposa, ecc.), quale ruolo aveva
# ciascun microfono numerato (Mic 1, Mic 2, ...). In base a questo e
# ai timestamp incorporati nei nomi dei file (i DJI Mic Mini 2S
# registrano a blocchi da 30 minuti), rinomina i .wav dentro
# audio/Mic <n>/ aggiungendo sezione, ruolo e contatore progressivo.
# ═══════════════════════════════════════════════════════════════════

_MIC_NOTE_LINE_RE = re.compile(r'^\s*mic\s*0*([0-9]+)\s+(.+?)\s*$', re.IGNORECASE)
_MIC_FILENAME_TS_RE = re.compile(r'(\d{8})_(\d{6})')
_MIC_ALREADY_SORTED_RE = re.compile(r'_orig_.+_\d+\.wav$', re.IGNORECASE)
_MIC_SESSION_GAP_TARGET = timedelta(minutes=30)
_MIC_SESSION_GAP_TOLERANCE = timedelta(minutes=2)


def slugify_mic_text(text: str) -> str:
    """Converte un nome di sezione o un ruolo (es. 'Dedica sposo per la
    sposa') in uno slug adatto al nome file: minuscolo, senza accenti/
    punteggiatura, spazi sostituiti da underscore."""
    s = (text or "").strip().lower()
    # Normalizza le vocali accentate più comuni prima di rimuovere il resto.
    s = (s.replace("à", "a").replace("è", "e").replace("é", "e")
           .replace("ì", "i").replace("ò", "o").replace("ù", "u"))
    s = re.sub(r"[^\w\s]", "", s, flags=re.UNICODE)
    s = re.sub(r"\s+", "_", s).strip("_")
    return s or "sezione"


def parse_mic_notes(text: str):
    """Analizza il testo libero delle note microfoni. Ritorna una lista di
    sezioni nell'ordine in cui compaiono nel testo, ciascuna un dict:
      {"name": <titolo originale>, "slug": <slug per nome file>,
       "single": <bool — sessione singola, non da raggruppare a blocchi
                  da 30 min>, "mics": {numero_mic: ruolo_originale}}
    Righe che non iniziano con 'Mic <numero>' (es. 'Altoparlante ...')
    sono l'intestazione di una nuova sezione, oppure — se non seguono
    subito un'intestazione — vengono ignorate ai fini della rinomina
    (nessun numero di mic esplicito a cui agganciarle)."""
    sections = []
    current = None
    for raw_line in (text or "").splitlines():
        line = raw_line.strip()
        if not line:
            continue
        m_mic = _MIC_NOTE_LINE_RE.match(line)
        if m_mic and current is not None:
            mic_num = int(m_mic.group(1))
            role = m_mic.group(2).strip()
            current["mics"][mic_num] = role
            continue
        # Intestazione di una nuova sezione (es. "Chiesa:", "Casa sposa
        # (lettera):"). Rimuovo i due punti finali se presenti.
        title = line[:-1].strip() if line.endswith(":") else line
        if not title:
            continue
        is_first_section = not sections
        low = title.lower()
        # Sezioni "singole" (durata < 30 min, sempre un solo file, nessun
        # raggruppamento a blocchi): riconosciute dalla parola "casa", o
        # quando è la primissima sezione ed è chiamata solo "sposo"/"sposa"
        # (sottinteso "a casa", prima della cerimonia).
        is_single = ("casa" in low) or (
            is_first_section and low in ("sposo", "sposa")
        )
        current = {"name": title, "slug": slugify_mic_text(title),
                   "single": is_single, "mics": {}}
        sections.append(current)
    return sections


def extract_mic_file_timestamp(path: Path):
    """Estrae la data/ora di inizio registrazione dal nome file (es.
    'TX01_MIC020_20260913_110829_orig.WAV' -> datetime 2026-09-13 11:08:29).
    Ritorna None se non riconosciuto."""
    m = _MIC_FILENAME_TS_RE.search(path.stem)
    if not m:
        return None
    try:
        return datetime.strptime(m.group(1) + m.group(2), "%Y%m%d%H%M%S")
    except ValueError:
        return None


def group_mic_files_by_session(files):
    """Ordina per timestamp i file .wav di UN SOLO microfono e li
    raggruppa in "sessioni" temporalmente consecutive. Se tra un file e il
    successivo passano circa 30 minuti esatti (tolleranza ±2 minuti) sono
    la continuazione della stessa registrazione lunga (blocchi da 30 min
    del DJI Mic Mini 2S) -> stessa sessione. Un gap diverso indica che la
    sessione precedente è finita (l'ultimo file dura tipicamente meno di
    30 minuti) e ne inizia una nuova. Ritorna una lista di sessioni,
    ciascuna una lista di Path in ordine cronologico; i file senza
    timestamp riconoscibile vengono ritornati a parte."""
    dated = [(f, extract_mic_file_timestamp(f)) for f in files]
    unreadable = [f for f, ts in dated if ts is None]
    dated = sorted([(f, ts) for f, ts in dated if ts is not None], key=lambda x: x[1])

    sessions = []
    current = []
    prev_ts = None
    for f, ts in dated:
        if prev_ts is not None:
            gap = ts - prev_ts
            if abs(gap - _MIC_SESSION_GAP_TARGET) > _MIC_SESSION_GAP_TOLERANCE:
                sessions.append(current)
                current = []
        current.append(f)
        prev_ts = ts
    if current:
        sessions.append(current)
    return sessions, unreadable


def build_mic_rename_plan(files, sections, mic_number):
    """Calcola la rinomina completa per tutti i file di UN microfono.
    Raggruppa i file in sessioni consecutive e le associa, in ordine
    cronologico, alle voci delle note che citano quel numero di mic
    (nello stesso ordine in cui compaiono nel testo). Se le sessioni
    rilevate sono più delle voci disponibili, quelle in eccesso vengono
    accodate all'ultima voce trovata (stessa sezione/ruolo, numerazione
    del contatore che riparte da 1 per ciascuna sessione fisica separata
    da un gap non compatibile con i 30 minuti).
    Ritorna una lista di tuple (path_originale, nuovo_nome_o_None)."""
    sessions, unreadable = group_mic_files_by_session(files)
    entries = [(s["slug"], s["mics"][mic_number]) for s in sections
               if mic_number in s["mics"]]

    result = [(f, None) for f in unreadable]
    for i, session_files in enumerate(sessions):
        if not entries:
            result.extend((f, None) for f in session_files)
            continue
        slug, role = entries[min(i, len(entries) - 1)]
        role_slug = slugify_mic_text(role)
        for counter, f in enumerate(session_files, start=1):
            new_name = f"{f.stem}_{slug}_{role_slug}_{counter}{f.suffix}"
            result.append((f, new_name))
    return result


def run_mic_auto_sort(audio_base: Path, log=None):
    """Esegue lo smistamento automatico dei microfoni: legge
    <audio_base>/note_microfoni.txt e, per ogni sottocartella 'Mic <n>'
    dentro <audio_base>, rinomina i file .wav in base alle sezioni
    descritte nelle note. I file già rinominati in una sessione precedente
    (nome che termina con '_<sezione>_<ruolo>_<numero>.wav') vengono
    saltati, così può essere rilanciato più volte senza doppie rinomine.
    Ritorna (rinominati, saltati)."""
    if log is None:
        log = lambda *a, **k: None
    audio_base = Path(audio_base)
    note_path = audio_base / "note_microfoni.txt"
    if not note_path.exists():
        log("  Nessun file note_microfoni.txt trovato: smistamento saltato.", "skip")
        return 0, 0
    try:
        text = note_path.read_text(encoding="utf-8")
    except OSError as exc:
        log(f"  ✗ Impossibile leggere le note microfoni: {exc}", "err")
        return 0, 0

    sections = parse_mic_notes(text)
    if not sections:
        log("  Note microfoni vuote o non interpretabili: smistamento saltato.", "warn")
        return 0, 0

    renamed = 0
    skipped = 0
    if not audio_base.exists():
        return 0, 0
    for mic_dir in sorted(audio_base.glob("Mic *")):
        if not mic_dir.is_dir():
            continue
        m = re.match(r"Mic\s+0*([0-9]+)", mic_dir.name, re.IGNORECASE)
        if not m:
            continue
        mic_number = int(m.group(1))
        wav_files = [f for f in mic_dir.iterdir()
                     if f.is_file() and f.suffix.lower() == ".wav"]
        todo = [f for f in wav_files if not _MIC_ALREADY_SORTED_RE.search(f.name)]
        if not todo:
            continue
        plan = build_mic_rename_plan(todo, sections, mic_number)
        for old_path, new_name in plan:
            if new_name is None:
                log(f"  ⚠ {old_path.name}: nessuna sezione/ruolo nelle note per Mic {mic_number} "
                    f"— lasciato invariato.", "warn")
                skipped += 1
                continue
            new_path = old_path.with_name(new_name)
            if new_path.exists():
                skipped += 1
                continue
            try:
                old_path.rename(new_path)
                renamed += 1
            except OSError as exc:
                log(f"  ✗ Errore rinominando {old_path.name}: {exc}", "err")
                skipped += 1
    log(f"  ✓ Smistamento microfoni completato: {renamed} file rinominati, {skipped} saltati.", "ok")
    return renamed, skipped


def dir_size(path: Path) -> int:
    """Dimensione totale (ricorsiva) di una cartella, in byte."""
    total = 0
    for p in path.rglob("*"):
        if p.is_file():
            try:
                total += p.stat().st_size
            except OSError:
                pass
    return total


def latest_file_date(*file_lists):
    """Ritorna la data (solo giorno, senza ora) più recente tra le date di
    modifica di tutti i file nelle liste passate, o None se non ci sono file
    leggibili. Usato per il filtro 'solo ultima data' (drone/mic)."""
    dates = []
    for lst in file_lists:
        for f in lst:
            try:
                dates.append(datetime.fromtimestamp(f.stat().st_mtime).date())
            except OSError:
                continue
    return max(dates) if dates else None


ALL_DATES_LABEL = "Tutte le date"


def format_date_selection(dates):
    """Selezione di date -> testo (es. "21/09/2026, 22/09/2026", in ordine
    cronologico). Nessuna data = "Tutte le date". È il formato tenuto nella
    variabile del filtro data e mostrato all'utente."""
    dates = sorted(set(dates))
    if not dates:
        return ALL_DATES_LABEL
    return ", ".join(d.strftime("%d/%m/%Y") for d in dates)


def parse_date_selection(text):
    """Testo del filtro data -> set di date(), oppure None se vale "Tutte le
    date" (nessun filtro) o il testo non contiene nessuna data valida."""
    if not text or text.strip() == ALL_DATES_LABEL:
        return None
    found = set()
    for token in text.split(","):
        try:
            found.add(datetime.strptime(token.strip(), "%d/%m/%Y").date())
        except ValueError:
            continue
    return found or None


def describe_date_selection(dates):
    """Per i log: "il 21/09/2026" oppure "le date 21/09/2026, 22/09/2026"."""
    dates = sorted(set(dates))
    if len(dates) == 1:
        return f"il {dates[0].strftime('%d/%m/%Y')}"
    return "le date " + ", ".join(d.strftime("%d/%m/%Y") for d in dates)


def filter_files_to_date(files, target_dates):
    """Filtra una lista di file mantenendo solo quelli la cui data di
    modifica (solo giorno) coincide con una delle date in target_dates
    (una singola date() oppure un insieme di date)."""
    if isinstance(target_dates, (set, frozenset, list, tuple)):
        wanted = set(target_dates)
    else:
        wanted = {target_dates}
    kept = []
    for f in files:
        try:
            if datetime.fromtimestamp(f.stat().st_mtime).date() in wanted:
                kept.append(f)
        except OSError:
            continue
    return kept


def get_volume_serial(path: Path):
    """Legge il Volume Serial Number di Windows del drive che contiene
    'path' (es. F:\\). È il numero assegnato in fase di formattazione: resta
    stabile finché non si riformatta il trasmettitore, ed è già ciò che
    permette a Explorer di trattare due drive con lo stesso nome visualizzato
    come dischi distinti. Ritorna una stringa tipo 'A1B2-C3D4', oppure None
    se non disponibile (non Windows, drive di rete, errore)."""
    if sys.platform != "win32":
        return None
    try:
        import ctypes
        drive = os.path.splitdrive(str(path))[0]
        if not drive:
            return None
        drive_root = drive + "\\"
        volume_serial = ctypes.c_uint32(0)
        ok = ctypes.windll.kernel32.GetVolumeInformationW(
            ctypes.c_wchar_p(drive_root), None, 0,
            ctypes.byref(volume_serial), None, None, None, 0)
        if not ok:
            return None
        serial = volume_serial.value
        return f"{(serial >> 16) & 0xFFFF:04X}-{serial & 0xFFFF:04X}"
    except Exception:
        return None


def _app_config_dir() -> Path:
    """Cartella dove salvare le impostazioni persistenti dell'app (accanto
    all'exe se compilato con PyInstaller, accanto allo script in sviluppo)."""
    if getattr(sys, "frozen", False):
        return Path(sys.executable).parent
    return Path(__file__).parent


def _paeth_predictor(a, b, c):
    p = a + b - c
    pa, pb, pc = abs(p - a), abs(p - b), abs(p - c)
    if pa <= pb and pa <= pc:
        return a
    if pb <= pc:
        return b
    return c


def _decode_png_rgba_rows(png_bytes: bytes):
    """Decodifica un PNG semplice (8 bit per canale, non interlacciato) in
    una lista di righe RGBA (una per riga, dall'alto in basso), usando solo
    zlib dalla libreria standard. Copre i color type più comuni (0, 2, 3,
    4, 6). Serve solo per costruire un'icona .ico "classica" con vero
    bitmap: non tutte le versioni di Tcl/Tk sanno leggere le icone in
    formato PNG-compresso dentro un .ico. Solleva un'eccezione se il PNG
    non è nel formato atteso — chi chiama deve gestirla."""
    if png_bytes[:8] != b"\x89PNG\r\n\x1a\n":
        raise ValueError("non è un PNG")

    pos = 8
    width = height = bit_depth = color_type = None
    palette = trns = None
    idat = bytearray()
    while pos < len(png_bytes):
        length = int.from_bytes(png_bytes[pos:pos + 4], "big")
        ctype = png_bytes[pos + 4:pos + 8]
        chunk = png_bytes[pos + 8:pos + 8 + length]
        if ctype == b"IHDR":
            width = int.from_bytes(chunk[0:4], "big")
            height = int.from_bytes(chunk[4:8], "big")
            bit_depth = chunk[8]
            color_type = chunk[9]
            if chunk[12] != 0:
                raise ValueError("PNG interlacciato non supportato")
        elif ctype == b"PLTE":
            palette = chunk
        elif ctype == b"tRNS":
            trns = chunk
        elif ctype == b"IDAT":
            idat += chunk
        elif ctype == b"IEND":
            break
        pos += 8 + length + 4  # dati chunk + CRC

    if width is None or bit_depth != 8 or color_type not in (0, 2, 3, 4, 6):
        raise ValueError("formato PNG non supportato")

    channels = {0: 1, 2: 3, 3: 1, 4: 2, 6: 4}[color_type]
    raw = zlib.decompress(bytes(idat))

    stride = width * channels
    prev = bytearray(stride)
    rows = []
    idx = 0
    for _ in range(height):
        filt = raw[idx]
        idx += 1
        line = bytearray(raw[idx:idx + stride])
        idx += stride
        for i in range(stride):
            a = line[i - channels] if i >= channels else 0
            b = prev[i]
            c = prev[i - channels] if i >= channels else 0
            if filt == 1:
                line[i] = (line[i] + a) & 0xFF
            elif filt == 2:
                line[i] = (line[i] + b) & 0xFF
            elif filt == 3:
                line[i] = (line[i] + (a + b) // 2) & 0xFF
            elif filt == 4:
                line[i] = (line[i] + _paeth_predictor(a, b, c)) & 0xFF
        rows.append(line)
        prev = line

    rgba_rows = []
    for line in rows:
        row = bytearray(width * 4)
        for x in range(width):
            if color_type == 6:
                r, g, b, a = line[x * 4:x * 4 + 4]
            elif color_type == 2:
                r, g, b = line[x * 3:x * 3 + 3]
                a = 255
            elif color_type == 4:
                g, a = line[x * 2:x * 2 + 2]
                r = b = g
            elif color_type == 3:
                pi = line[x]
                r, g, b = palette[pi * 3:pi * 3 + 3]
                a = trns[pi] if trns and pi < len(trns) else 255
            else:  # color_type == 0, grayscale
                g = line[x]
                r = g_ = b = g
                a = 255
            row[x * 4:x * 4 + 4] = bytes((r, g, b, a))
        rgba_rows.append(bytes(row))
    return width, height, rgba_rows


def _build_classic_ico(width: int, height: int, rgba_rows) -> bytes:
    """Costruisce i byte di un file .ico con un vero bitmap classico
    (BITMAPINFOHEADER a 32 bit, XOR/AND mask), il formato che qualsiasi
    versione di Tcl/Tk sa leggere — a differenza delle icone moderne
    PNG-compresse dentro il .ico, che alcune versioni non supportano."""
    xor_data = bytearray()
    for row in reversed(rgba_rows):  # bitmap: dal basso verso l'alto
        for x in range(width):
            r, g, b, a = row[x * 4:x * 4 + 4]
            xor_data += bytes((b, g, r, a))

    # AND mask a 1 bit/pixel, tutta a zero: la trasparenza reale la porta
    # già il canale alpha del bitmap a 32 bit.
    row_bytes = ((width + 31) // 32) * 4
    and_data = bytes(row_bytes * height)

    bmp_header = struct.pack(
        "<IiiHHIIiiII",
        40, width, height * 2, 1, 32, 0, 0, 0, 0, 0, 0,
    )
    image_data = bmp_header + bytes(xor_data) + and_data

    w = width if width < 256 else 0
    h = height if height < 256 else 0
    header = struct.pack("<HHH", 0, 1, 1)
    entry = struct.pack(
        "<BBBBHHII",
        w, h, 0, 0,
        1, 32,
        len(image_data),
        6 + 16,
    )
    return header + entry + image_data


def _write_ico_from_png(png_bytes: bytes, ico_path: Path):
    """Scrive su disco un'icona .ico a partire da un PNG embedded. Prova
    prima a costruire un vero bitmap classico (compatibile con qualsiasi
    versione di Tcl/Tk); se la decodifica del PNG fallisse per qualche
    motivo, ripiega su un .ico "minimale" che incapsula il PNG così com'è
    (funziona solo su Tk abbastanza recenti, ma è meglio di niente)."""
    try:
        width, height, rows = _decode_png_rgba_rows(png_bytes)
        ico_bytes = _build_classic_ico(width, height, rows)
    except Exception:
        width = height = 64
        if png_bytes[:8] == b"\x89PNG\r\n\x1a\n":
            width = int.from_bytes(png_bytes[16:20], "big")
            height = int.from_bytes(png_bytes[20:24], "big")
        w = width if width < 256 else 0
        h = height if height < 256 else 0
        header = struct.pack("<HHH", 0, 1, 1)
        entry = struct.pack(
            "<BBBBHHII",
            w, h, 0, 0, 1, 32, len(png_bytes), 6 + 16,
        )
        ico_bytes = header + entry + png_bytes
    with open(ico_path, "wb") as f:
        f.write(ico_bytes)


def load_tx_names() -> dict:
    """Carica la mappa {seriale_volume: nome_trasmettitore} salvata su disco.
    Ritorna un dizionario vuoto se il file non esiste o è illeggibile."""
    path = _app_config_dir() / TX_NAMES_CONFIG_FILE
    if not path.exists():
        return {}
    try:
        with open(path, "r", encoding="utf-8") as f:
            data = json.load(f)
        if isinstance(data, dict):
            return data
    except Exception:
        pass
    return {}


def save_tx_names(mapping: dict):
    """Salva su disco la mappa {seriale_volume: nome_trasmettitore}."""
    path = _app_config_dir() / TX_NAMES_CONFIG_FILE
    try:
        with open(path, "w", encoding="utf-8") as f:
            json.dump(mapping, f, ensure_ascii=False, indent=2)
    except OSError:
        pass


def load_subfolder_prefs() -> set:
    """Carica l'elenco delle cartelle progetto aggiuntive spuntate l'ultima
    volta (progetto/musica/export/sfx/vfx/audio AI/logo...), così restano
    scelte anche riapribndo il programma. progetto/musica/export sono
    imprescindibili e vengono sempre incluse a prescindere dal file."""
    path = _app_config_dir() / SUBFOLDER_PREFS_FILE
    selected = set(MANDATORY_SUBFOLDERS)
    if not path.exists():
        return selected
    try:
        with open(path, "r", encoding="utf-8") as f:
            data = json.load(f)
        if isinstance(data, list):
            selected |= {name for name in data if isinstance(name, str)}
    except Exception:
        pass
    return selected


def save_subfolder_prefs(selected):
    """Salva su disco l'elenco delle cartelle progetto aggiuntive spuntate."""
    path = _app_config_dir() / SUBFOLDER_PREFS_FILE
    try:
        with open(path, "w", encoding="utf-8") as f:
            json.dump(sorted(selected), f, ensure_ascii=False, indent=2)
    except OSError:
        pass


def _changelog_to_json(changelog):
    """Converte la struttura Python [(versione, [voci...]), ...] nel formato
    JSON leggibile/modificabile a mano: lista di {"version": ..., "entries": [...]}."""
    return [{"version": version, "entries": list(entries)} for version, entries in changelog]


def _changelog_from_json(data):
    """Converte il JSON caricato da disco nella struttura Python usata dalla
    finestra Changelog. Ritorna None se il formato non è quello atteso, così
    chi chiama può ripiegare sul changelog integrato senza far esplodere l'app."""
    if not isinstance(data, list):
        return None
    result = []
    for item in data:
        if not isinstance(item, dict):
            return None
        version = item.get("version")
        entries = item.get("entries")
        if not isinstance(version, str) or not isinstance(entries, list):
            return None
        if not all(isinstance(e, str) for e in entries):
            return None
        result.append((version, entries))
    return result


def load_changelog() -> list:
    """Carica la cronologia versioni da mdo_changelog.json, accanto
    all'exe/allo script (vedi _app_config_dir). Se il file non esiste ancora
    lo crea con il contenuto integrato (CHANGELOG), così da subito c'è un
    file modificabile a mano senza dover ricompilare il programma. Se il
    file esiste ma è illeggibile o mal formattato, usa comunque il
    changelog integrato come rete di sicurezza."""
    path = _app_config_dir() / CHANGELOG_FILE
    if not path.exists():
        save_changelog(CHANGELOG)
        return CHANGELOG
    try:
        with open(path, "r", encoding="utf-8") as f:
            data = json.load(f)
        parsed = _changelog_from_json(data)
        if parsed is not None:
            # Versioni presenti nel programma ma non ancora nel file su disco
            # (es. dopo un aggiornamento): le aggiungo in cima, senza toccare
            # le voci già presenti (che potresti aver modificato a mano).
            known = {v for v, _ in parsed}
            missing = [(v, e) for v, e in CHANGELOG if v not in known]
            if missing:
                parsed = missing + parsed
                save_changelog(parsed)
            return parsed
    except Exception:
        pass
    return CHANGELOG


def save_changelog(changelog):
    """Scrive la cronologia versioni su mdo_changelog.json, in un formato
    pensato per essere modificato anche a mano con un editor di testo."""
    path = _app_config_dir() / CHANGELOG_FILE
    try:
        with open(path, "w", encoding="utf-8") as f:
            json.dump(_changelog_to_json(changelog), f, ensure_ascii=False, indent=2)
    except OSError:
        pass


# ─────────────────────────────────────────────
# METADATI XML — lettura file NonRealTimeMeta
# (da leggi_metadati.py, invariato)
# ─────────────────────────────────────────────
def trova_testo(root, path):
    """Cerca un elemento e restituisce None se non esiste, senza far esplodere lo script."""
    return root.find(path, NS)


def leggi_metadati_file(path):
    """Estrae i dati principali da un file XML. Ritorna un dizionario."""
    try:
        tree = ET.parse(path)
        root = tree.getroot()
    except ET.ParseError as e:
        return {"file": path.name, "errore": f"XML non valido: {e}", "tipo": "xml"}

    dati = {"file": path.name, "errore": None, "tipo": "xml"}

    dur_el = trova_testo(root, "m:Duration")
    frame_count = int(dur_el.get("value")) if dur_el is not None else None

    video_frame = trova_testo(root, "m:VideoFormat/m:VideoFrame")
    fps_str = video_frame.get("captureFps") if video_frame is not None else None
    dati["fps"] = fps_str

    fps_num = None
    if fps_str:
        try:
            fps_num = float(fps_str.rstrip("pi"))
        except ValueError:
            pass

    if frame_count is not None and fps_num:
        secondi = frame_count / fps_num
        dati["durata"] = f"{int(secondi // 60)}:{secondi % 60:05.2f}"
    else:
        dati["durata"] = "?"

    creation = trova_testo(root, "m:CreationDate")
    if creation is not None:
        raw = creation.get("value")
        dati["data_creazione"] = raw
        try:
            dt = datetime.fromisoformat(raw)
            dati["data_creazione"] = dt.strftime("%Y-%m-%d %H:%M:%S")
        except ValueError:
            pass
    else:
        dati["data_creazione"] = "?"

    video_layout = trova_testo(root, "m:VideoFormat/m:VideoLayout")
    if video_layout is not None:
        dati["risoluzione"] = f'{video_layout.get("pixel")}x{video_layout.get("numOfVerticalLine")}'
        dati["aspect"] = video_layout.get("aspectRatio")
    else:
        dati["risoluzione"] = "?"
        dati["aspect"] = "?"

    dati["codec_video"] = video_frame.get("videoCodec") if video_frame is not None else "?"

    audio_format = trova_testo(root, "m:AudioFormat")
    dati["canali_audio"] = audio_format.get("numOfChannel") if audio_format is not None else "?"

    device = trova_testo(root, "m:Device")
    if device is not None:
        dati["camera"] = f'{device.get("manufacturer", "")} {device.get("modelName", "")}'.strip()
        dati["seriale"] = device.get("serialNo", "?")
    else:
        dati["camera"] = "?"
        dati["seriale"] = "?"

    lens = trova_testo(root, "m:Lens")
    dati["obiettivo"] = lens.get("modelName") if lens is not None else "?"

    ltc_table = trova_testo(root, "m:LtcChangeTable")
    if ltc_table is not None:
        primo_change = ltc_table.find("m:LtcChange", NS)
        dati["timecode_iniziale"] = primo_change.get("value") if primo_change is not None else "?"
    else:
        dati["timecode_iniziale"] = "?"

    gamma_item = root.find(
        ".//m:Group[@name='CameraUnitMetadataSet']/m:Item[@name='CaptureGammaEquation']", NS
    )
    dati["profilo_colore"] = gamma_item.get("value") if gamma_item is not None else "?"

    return dati


# ─────────────────────────────────────────────
# METADATI SRT — lettura file .srt di telemetria
# (i drone DJI incidono ISO/otturatore/diaframma/GPS/altitudine come
# overlay di sottotitoli ad ogni frame; qui estraiamo i valori principali
# in un dizionario con la stessa "forma" di leggi_metadati_file, così la
# tabella e il dettaglio della scheda METADATI funzionano identici sia
# per XML Sony che per SRT DJI)
# ─────────────────────────────────────────────
_SRT_TIMECODE_RE = re.compile(r"(\d{2}:\d{2}:\d{2}[,.]\d{3})\s*-->\s*(\d{2}:\d{2}:\d{2}[,.]\d{3})")
_SRT_DATE_RE = re.compile(r"(\d{4}-\d{2}-\d{2}[ T]\d{2}:\d{2}:\d{2})")
_SRT_FIELD_RE = re.compile(r"\[?\s*([A-Za-z_]+)\s*:\s*([-+0-9./A-Za-z_]+)\s*\]?")
_SRT_LAT_RE = re.compile(r"latitude\s*:\s*([-\d.]+)", re.IGNORECASE)
_SRT_LON_RE = re.compile(r"longitude\s*:\s*([-\d.]+)", re.IGNORECASE)
_SRT_ALT_RE = re.compile(r"rel_alt\s*:\s*([-\d.]+)", re.IGNORECASE)


def _srt_timecode_to_seconds(tc: str) -> float:
    tc = tc.replace(",", ".")
    h, m, s = tc.split(":")
    return int(h) * 3600 + int(m) * 60 + float(s)


def leggi_metadati_srt_file(path):
    """Estrae i dati di telemetria principali da un file .srt (overlay DJI).
    Ritorna un dizionario con la stessa forma di leggi_metadati_file, così
    può essere mostrato nella stessa tabella/dettaglio degli XML Sony."""
    try:
        testo = path.read_text(encoding="utf-8", errors="ignore")
    except OSError as e:
        return {"file": path.name, "errore": f"impossibile leggere il file: {e}", "tipo": "srt"}

    if not testo.strip():
        return {"file": path.name, "errore": "file SRT vuoto", "tipo": "srt"}

    dati = {"file": path.name, "errore": None, "tipo": "srt"}

    timecodes = _SRT_TIMECODE_RE.findall(testo)
    if timecodes:
        durata_s = _srt_timecode_to_seconds(timecodes[-1][1]) - _srt_timecode_to_seconds(timecodes[0][0])
        dati["durata"] = f"{int(durata_s // 60)}:{durata_s % 60:05.2f}"
        dati["timecode_iniziale"] = timecodes[0][0]
    else:
        dati["durata"] = "?"
        dati["timecode_iniziale"] = "?"

    data_match = _SRT_DATE_RE.search(testo)
    dati["data_creazione"] = data_match.group(1) if data_match else "?"

    campi = dict(_SRT_FIELD_RE.findall(testo))
    dati["iso"] = campi.get("iso", "?")
    dati["shutter"] = campi.get("shutter", "?")
    dati["diaframma"] = campi.get("fnum", "?")
    dati["ev"] = campi.get("ev", "?")
    dati["color_temp"] = campi.get("ct", "?")
    dati["focale"] = campi.get("focal_len", "?")

    lat = _SRT_LAT_RE.search(testo)
    lon = _SRT_LON_RE.search(testo)
    dati["gps"] = f"{lat.group(1)}, {lon.group(1)}" if (lat and lon) else "?"

    alt_values = _SRT_ALT_RE.findall(testo)
    if alt_values:
        try:
            alts = [float(a) for a in alt_values]
            dati["altitudine"] = f"{min(alts):.1f} – {max(alts):.1f} m"
        except ValueError:
            dati["altitudine"] = "?"
    else:
        dati["altitudine"] = "?"

    # campi non disponibili in un SRT (per allineare la struttura con l'XML)
    dati["fps"] = "?"
    dati["risoluzione"] = "?"
    dati["aspect"] = "?"
    dati["codec_video"] = "?"
    dati["canali_audio"] = "?"
    dati["camera"] = "DJI (da SRT)"
    dati["seriale"] = "?"
    dati["obiettivo"] = f'{dati["focale"]} mm' if dati["focale"] != "?" else "?"
    dati["profilo_colore"] = "?"

    return dati


# ─────────────────────────────────────────────
# WORKPANEL — log, stato, ETA, barra di avanzamento e stop,
# riutilizzato identico nelle schede IMPORTA e PROXY
# per evitare di duplicare la stessa logica due volte.
# ─────────────────────────────────────────────
