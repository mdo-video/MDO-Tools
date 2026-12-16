import asyncio
import json
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path
import threading
import flet as ft
import engine as en
import ingest
import time
LOGO = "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"

VERSION = "8.0.0-alpha.2"
SEED = "#2DD4BF"
BG = "#101820"
CARD = "#1B2933"
VIDEO = {".mp4", ".mov", ".mts", ".m2ts"}
MEDIA = VIDEO | {".xml", ".srt", ".lrf", ".osv", ".wav", ".jpg", ".jpeg", ".dng", ".arw"}

def copy_tree(source, target, stop, progress):
    source, target = source.resolve(), target.resolve()
    if not source.is_dir():
        raise ValueError("Origine non valida")
    if target == source or source in target.parents or target in source.parents:
        raise ValueError("Origine e destinazione devono essere indipendenti")
    files = [p for p in source.rglob("*") if p.is_file() and not p.is_symlink() and p.suffix.lower() in MEDIA]
    if not files:
        raise ValueError("Nessun file multimediale trovato")
    total = sum(p.stat().st_size for p in files)
    target.mkdir(parents=True, exist_ok=True)
    if shutil.disk_usage(target).free < sum(p.stat().st_size for p in files if not (target / p.relative_to(source)).exists()):
        raise OSError("Spazio libero insufficiente")
    done = 0
    for p in files:
        if stop.is_set():
            raise InterruptedError("Importazione interrotta")
        dst = target / p.relative_to(source)
        dst.parent.mkdir(parents=True, exist_ok=True)
        en.verified_copy(p, dst)
        done += p.stat().st_size
        progress(done / max(total, 1), p.name)
    return len(files)

def project(root):
    for name in ("footage", "audio", "progetto", "musica", "export"):
        (root / name).mkdir(parents=True, exist_ok=True)

def encode(src, dst, proxy, stop):
    ff = en.find_ffmpeg()
    if not ff:
        raise RuntimeError("FFmpeg non trovato")
    if dst.exists():
        raise FileExistsError(str(dst))
    dst.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=dst.parent) as tmp:
        out = Path(tmp) / "output.mp4"
        args = [ff, "-nostdin", "-v", "error", "-i", str(src), "-map", "0:v:0", "-map", "0:a?", "-vf", "scale=1920:1080:force_original_aspect_ratio=decrease:force_divisible_by=2", "-c:v", "libx264", "-preset", "fast"]
        args += ["-b:v", "16M", "-c:a", "aac", "-b:a", "320k"] if proxy else ["-crf", "23", "-c:a", "aac", "-b:a", "192k"]
        args += [str(out)]
        with tempfile.TemporaryFile() as err:
            p = subprocess.Popen(args, stderr=err, creationflags=en._SUBPROCESS_FLAGS)
            while p.poll() is None:
                if stop.wait(.2):
                    p.terminate()
                    try: p.wait(timeout=5)
                    except subprocess.TimeoutExpired: p.kill(); p.wait()
                    raise InterruptedError("Elaborazione interrotta")
            if p.returncode:
                err.seek(0)
                raise RuntimeError(err.read().decode(errors="replace")[-2000:])
        en.verified_copy(out, dst)

async def main(page: ft.Page):
    page.title = "MDO Tools · Fluid"
    page.theme = ft.Theme(use_material3=True, color_scheme_seed=SEED)
    page.theme_mode = ft.ThemeMode.DARK
    page.bgcolor = BG
    page.padding = 20
    page.window.width = 1180
    page.window.height = 780
    page.window.min_width = 760
    page.window.min_height = 550
    labels = ["Automatico", "Importa", "Cartelle progetto", "Proxy", "Compressione", "Metadati"]
    icons = [ft.Icons.AUTO_AWESOME, ft.Icons.DOWNLOAD, ft.Icons.FOLDER, ft.Icons.VIDEO_LIBRARY, ft.Icons.COMPRESS, ft.Icons.INFO_OUTLINE]
    descriptions = ["Copia verificata e preparazione progetto", "Copia sicura da scheda o cartella", "Crea le cartelle di lavoro standard", "Genera proxy H.264 a 1080p", "Comprimi clip in H.264", "Leggi XML Sony e SRT DJI"]
    mode = 0
    stop = threading.Event()
    busy = False
    source = ft.TextField(label="Origine", expand=True)
    dest = ft.TextField(label="Destinazione / progetto", expand=True)
    status = ft.Text("Pronto")
    log = ft.Text(selectable=True)
    bar = ft.ProgressBar(value=0, color=SEED)
    heading = ft.Text(labels[0], size=30, weight=ft.FontWeight.BOLD)
    description = ft.Text(descriptions[0], color="#AABDC5")
    model = ft.Dropdown(label="Dispositivo", value="AUTO", options=[ft.dropdown.Option(x) for x in ["AUTO", "FX30", "A6700", "MINI 4 PRO", "OSMO 360", "MIC MINI 2S"]], expand=True)
    dates = ft.TextField(label="Date DJI (GG/MM/AAAA, separate da virgola)", hint_text="Vuoto = tutte", expand=True)
    card_no = ft.TextField(label="Numero scheda (0 = unica)", value="0", expand=True)
    mic_no = ft.TextField(label="Numero microfono", value="1", expand=True)
    backup = ft.TextField(label="Secondo disco / backup (facoltativo)", expand=True)
    notes = ft.TextField(label="Note microfoni (facoltative)", multiline=True, min_lines=2)
    eta = ft.Text("Tempo rimanente: —", color="#AABDC5")
    started = 0.0
    picker_target = source
    def picked(e):
        if e.path:
            picker_target.value = e.path
        elif e.files:
            picker_target.value = e.files[0].path
        page.update()
    picker = ft.FilePicker(on_result=picked)
    page.overlay.append(picker)
    def browse(which):
        nonlocal picker_target
        picker_target = which
        if which is source and mode == 5:
            picker.pick_files(allowed_extensions=["xml", "srt"])
        else:
            picker.get_directory_path()
    def change(e):
        nonlocal mode
        mode = e.control.selected_index
        heading.value = labels[mode]
        description.value = descriptions[mode]
        source.visible = mode != 2
        source_button.visible = mode != 2
        dest.visible = mode != 5
        dest_button.visible = mode != 5
        options_panel.visible = mode in (0, 1)
        sort_btn.visible = mode == 3
        page.update()
    def progress(v, msg):
        bar.value = v
        status.value = msg
        eta.value = "Tempo rimanente: " + (en.format_duration((time.monotonic()-started)*(1-v)/v) if 0 < v < 1 and started else "—")
        page.update()
    async def start(e):
        nonlocal busy, started
        if busy:
            return
        selected = mode
        src_text, dst_text = source.value.strip(), dest.value.strip()
        if (selected != 2 and not src_text) or (selected != 5 and not dst_text):
            status.value = "Seleziona i percorsi richiesti"
            page.update()
            return
        src, dst = Path(src_text), Path(dst_text)
        selected_model, selected_dates, selected_backup, selected_notes = model.value, dates.value, backup.value.strip(), notes.value.strip()
        try:
            number, mic_number = int(card_no.value), int(mic_no.value)
            if number < 0 or mic_number < 1: raise ValueError()
        except ValueError:
            status.value = "Numero scheda o microfono non valido"; page.update(); return
        busy = True
        started = time.monotonic()
        stop.clear()
        run.disabled = True
        nav.disabled = True
        log.value = ""
        progress(0, "In corso")
        def work():
            if selected in (0, 1):
                device, plan = ingest.plan_card(src, selected_model, selected_dates, number, mic_number)
                count = ingest.execute_plan(src, dst, plan, selected_backup or None, stop, progress)
                if selected == 0:
                    project(dst)
                    dirs = {dst / rel.parent for _, rel in plan if rel.parts[0] == "footage"}
                    for folder in dirs:
                        ingest.organize(folder, stop)
                    if device == "MIC MINI 2S" and selected_notes:
                        note = dst / "audio" / "note_microfoni.txt"
                        if note.exists() and note.read_text(encoding="utf-8") != selected_notes:
                            raise FileExistsError("Note già presenti e diverse: non sovrascritte")
                        note.write_text(selected_notes, encoding="utf-8")
                        en.run_mic_auto_sort(dst / "audio")
                return f"{device}: {count} file verificati"
            if selected == 2:
                project(dst)
                return "Cartelle create"
            if selected in (3, 4):
                if not src.is_dir():
                    raise ValueError("Cartella origine non valida")
                if src.resolve() == dst.resolve() or src.resolve() in dst.resolve().parents or dst.resolve() in src.resolve().parents:
                    raise ValueError("Scegli una destinazione indipendente")
                files = [p for p in src.rglob("*") if p.is_file() and p.suffix.lower() in VIDEO]
                if not files:
                    raise ValueError("Nessuna clip trovata")
                for i, p in enumerate(files):
                    if stop.is_set(): raise InterruptedError("Interrotto")
                    rel = p.relative_to(src)
                    out = dst / rel.parent / (rel.name + ("_proxy.mp4" if selected == 3 else "_compressed.mp4"))
                    encode(p, out, selected == 3, stop)
                    progress((i + 1) / len(files), p.name)
                return f"{len(files)} clip elaborate"
            if src.suffix.lower() not in (".xml", ".srt"):
                raise ValueError("Scegli un file XML o SRT")
            data = en.leggi_metadati_file(src) if src.suffix.lower() == ".xml" else en.leggi_metadati_srt_file(src)
            if data.get("errore"): raise ValueError(data["errore"])
            return json.dumps(data, ensure_ascii=False, indent=2, default=str)
        try:
            log.value = await asyncio.to_thread(work)
            progress(1, "Completato")
        except Exception as exc:
            log.value = str(exc)
            status.value = "Interrotto" if isinstance(exc, InterruptedError) else "Errore"
        finally:
            busy = False
            nav.disabled = False
            run.disabled = False
            page.update()
    async def scan(e):
        if busy: return
        drives = await asyncio.to_thread(en.list_removable_drives)
        log.value = "\n".join(f"{letter}  {name}  {hint or 'Non riconosciuto'}" for letter, name, hint in drives) if drives else "Nessun drive rilevato"
        page.update()
    async def organize_now(e):
        if busy: return
        try:
            if not source.value.strip(): raise ValueError("Scegli una cartella")
            moved = await asyncio.to_thread(ingest.organize, Path(source.value), threading.Event())
            log.value = f"{moved} file organizzati"
        except Exception as exc: log.value = str(exc)
        page.update()
    sort_btn = ft.OutlinedButton("Ordina XML / SRT / proxy nativi", on_click=organize_now, visible=False)
    run = ft.FilledButton("Avvia", icon=ft.Icons.PLAY_ARROW, on_click=start)
    nav = ft.NavigationRail(selected_index=0, extended=True, min_extended_width=210, bgcolor=CARD, destinations=[ft.NavigationRailDestination(icon=i, label=l) for l,i in zip(labels,icons)], on_change=change)
    source_button = ft.IconButton(ft.Icons.FOLDER_OPEN, tooltip="Sfoglia", on_click=lambda e: browse(source))
    dest_button = ft.IconButton(ft.Icons.FOLDER_OPEN, tooltip="Sfoglia", on_click=lambda e: browse(dest))
    options_panel = ft.Column([ft.Text("Impostazioni importazione", weight=ft.FontWeight.BOLD), ft.Row([model, ft.OutlinedButton("Rileva drive", on_click=scan)]), dates, ft.Row([card_no, mic_no]), ft.Row([backup, ft.IconButton(ft.Icons.FOLDER_OPEN, on_click=lambda e: browse(backup))]), notes], spacing=12)
    page.add(ft.Row([ft.Image(src_base64=LOGO, width=48, height=48), ft.Text("MDO Tools", size=25, weight=ft.FontWeight.BOLD), ft.Text(VERSION, color="#AABDC5")]), ft.Row([ft.Container(nav, border_radius=18), ft.VerticalDivider(width=10), ft.Column([heading, description, ft.Container(ft.Column([ft.Row([source, source_button]), ft.Row([dest, dest_button]), options_panel, sort_btn, ft.Row([run, ft.OutlinedButton("Interrompi", icon=ft.Icons.STOP, on_click=lambda e: stop.set())])], spacing=18), bgcolor=CARD, padding=24, border_radius=22), ft.Container(ft.Column([status, bar, eta, log], spacing=14), bgcolor=CARD, padding=24, border_radius=22)], expand=True, scroll=ft.ScrollMode.AUTO)], expand=True, vertical_alignment=ft.CrossAxisAlignment.START))

def self_test():
    with tempfile.TemporaryDirectory() as tmp:
        root = Path(tmp)
        src = root / "sd"
        src.mkdir()
        (src / "clip.mp4").write_bytes(b"test")
        dst = root / "project"
        project(dst)
        assert copy_tree(src, dst / "footage", threading.Event(), lambda *a: None) == 1
        assert (dst / "footage" / "clip.mp4").read_bytes() == b"test"
        assert copy_tree(src, dst / "footage", threading.Event(), lambda *a: None) == 1
        (src / "clip.mp4").write_bytes(b"diff")
        try: copy_tree(src, dst / "footage", threading.Event(), lambda *a: None)
        except FileExistsError: pass
        else: raise AssertionError("Collisione non bloccata")
        assert (dst / "footage" / "clip.mp4").read_bytes() == b"test"
    with tempfile.TemporaryDirectory() as tmp:
        root = Path(tmp)
        sd = root / "sd"
        clips = sd / en.SONY_CLIP_DIR
        clips.mkdir(parents=True)
        (clips / "FX300001.MP4").write_bytes(b"clip")
        (clips / "FX300001M01.XML").write_bytes(b"xml")
        model, plan = ingest.plan_card(sd, "FX30")
        assert model == "FX30" and len(plan) == 2
        job = root / "job"
        assert ingest.execute_plan(sd, job, plan, None, threading.Event(), lambda *a: None) == 2
        camera = job / "footage" / "FX30"
        assert ingest.organize(camera, threading.Event()) == 1
        assert (camera / "XML" / "FX300001M01.XML").read_bytes() == b"xml"
        assert (clips / "FX300001M01.XML").exists()
        drone = root / "drone" / en.DJI_DCIM_DIR
        drone.mkdir(parents=True)
        (drone / "a.OSV").write_bytes(b"360")
        (drone / "a.WAV").write_bytes(b"audio")
        model, plan = ingest.plan_card(root / "drone", "OSMO 360")
        assert any(str(rel).replace(chr(92), "/") == "footage/OSMO 360/audio 360/a.WAV" for _, rel in plan)
    print("Self-test OK")

if __name__ == "__main__":
    if "--self-test" in sys.argv:
        self_test()
    else:
        ft.app(target=main)
