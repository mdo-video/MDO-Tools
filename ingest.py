"""Media-aware ingest. Source cards are read-only; all copies are verified."""
from pathlib import Path
import shutil
import engine as en

def plan_card(source, model, date_text="", number=0, mic_number=1):
    source = Path(source)
    model = model.strip().upper()
    if model == "AUTO":
        hint = en._quick_camera_hint(source) or ""
        if "FX30" in hint: model = "FX30"
        elif "A6700" in hint: model = "A6700"
        elif "OSMO" in hint: model = "OSMO 360"
        elif "MINI 4" in hint: model = "MINI 4 PRO"
        elif "MIC" in hint.upper(): model = "MIC MINI 2S"
        else: raise ValueError("Dispositivo non riconosciuto: seleziona il modello manualmente")
    dates = en.parse_date_selection(date_text) if date_text.strip() else None
    if date_text.strip() and not dates and date_text.strip().lower() not in ("tutte", "tutte le date"):
        raise ValueError("Date non valide: usa GG/MM/AAAA")
    base = Path("footage") / model
    if number:
        base /= str(number)
    plan = []
    def add(files, dest, apply_dates=False):
        if dates and apply_dates:
            files = en.filter_files_to_date(files, dates)
        for f in files:
            if f.is_symlink(): raise ValueError(f"Link simbolico non supportato: {f}")
            plan.append((f, dest / f.name))
    if model in ("FX30", "A6700"):
        found = en.find_sony_files(source)
        for key in ("clip", "xml", "sub", "avchd"):
            add(found[key], base)
        add(en.find_sony_dcim_photos(source), Path("Foto"))
    elif model in ("MINI 4 PRO", "OSMO 360"):
        found = en.find_dji_files(source)
        for key in ("video", "altro"):
            add(found[key], base, True)
        add(found["audio"], base / "audio 360" if model == "OSMO 360" else base, True)
        add(found["foto"], Path("Foto"), True)
    elif model == "MIC MINI 2S":
        found = en.find_dji_mic_files(source)["audio"]
        guessed = en.detect_mic_number_from_files(found)
        if guessed is not None and guessed != mic_number:
            raise ValueError(f"Il drive sembra Mic {guessed}: correggi il numero del microfono")
        add(found, Path("audio") / f"Mic {mic_number}", True)
    else:
        raise ValueError("Modello non supportato")
    if not plan:
        raise ValueError("Nessun file trovato per modello e date selezionati")
    seen = set()
    for src, rel in plan:
        key = str(rel).casefold()
        if key in seen: raise FileExistsError(f"Due file hanno la stessa destinazione: {rel}")
        seen.add(key)
    return model, plan

def execute_plan(source, root, plan, backup, stop, progress):
    source, root = Path(source).resolve(), Path(root).resolve()
    if source == root or source in root.parents or root in source.parents:
        raise ValueError("Origine e progetto devono essere indipendenti")
    roots = [root]
    if backup:
        backup = Path(backup).resolve()
        ok, reason = en.validate_backup_destination(root, backup, [source])
        if not ok: raise ValueError(reason)
        roots.append(backup / root.name)
    for target in roots:
        target.mkdir(parents=True, exist_ok=True)
        for src, rel in plan:
            if not (target / rel).resolve().is_relative_to(target):
                raise ValueError(f"Destinazione fuori dal progetto: {rel}")
        required = sum(src.stat().st_size for src, rel in plan if not (target / rel).exists())
        if shutil.disk_usage(target).free < required: raise OSError(f"Spazio insufficiente: {target}")
    total = sum(src.stat().st_size for src, rel in plan) * len(roots)
    done = 0
    for src, rel in plan:
        for target in roots:
            if stop.is_set(): raise InterruptedError("Importazione interrotta")
            dst = target / rel
            dst.parent.mkdir(parents=True, exist_ok=True)
            en.verified_copy(src, dst)
            done += src.stat().st_size
            progress(done / max(total, 1), str(rel))
    return len(plan)

def organize(folder, stop):
    """Organize sidecars/native proxies; never replace an existing file."""
    folder = Path(folder)
    moved = 0
    for p in list(folder.iterdir()):
        if stop.is_set(): raise InterruptedError("Smistamento interrotto")
        if not p.is_file() or p.is_symlink(): continue
        ext = p.suffix.lower()
        if ext == ".xml": dst = folder / "XML" / p.name
        elif ext == ".srt": dst = folder / "SRT" / p.name
        elif ext == ".lrf": dst = folder / "Proxies" / (p.stem + "_Proxy.mp4")
        elif ext == ".mp4" and p.stem.upper().endswith("S03"): dst = folder / "Proxies" / (p.stem[:-3] + "_Proxy.mp4")
        else: continue
        dst.parent.mkdir(exist_ok=True)
        en.safe_move(p, dst)
        moved += 1
    return moved
