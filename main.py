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

VERSION = "8.0.0-alpha.1"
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
        page.update()
    def progress(v, msg):
        bar.value = v
        status.value = msg
        page.update()
    async def start(e):
        nonlocal busy
        if busy:
            return
        selected = mode
        src_text, dst_text = source.value.strip(), dest.value.strip()
        if (selected != 2 and not src_text) or (selected != 5 and not dst_text):
            status.value = "Seleziona i percorsi richiesti"
            page.update()
            return
        src, dst = Path(src_text), Path(dst_text)
        busy = True
        stop.clear()
        run.disabled = True
        nav.disabled = True
        log.value = ""
        progress(0, "In corso")
        def work():
            if selected in (0, 1):
                if selected == 0:
                    if src.resolve() == dst.resolve() or src.resolve() in dst.resolve().parents or dst.resolve() in src.resolve().parents:
                        raise ValueError("Origine e progetto devono essere indipendenti")
                    project(dst)
                count = copy_tree(src, dst / "footage" if selected == 0 else dst, stop, progress)
                return f"{count} file verificati"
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
    run = ft.FilledButton("Avvia", icon=ft.Icons.PLAY_ARROW, on_click=start)
    nav = ft.NavigationRail(selected_index=0, extended=True, min_extended_width=210, bgcolor=CARD, destinations=[ft.NavigationRailDestination(icon=i, label=l) for l,i in zip(labels,icons)], on_change=change)
    source_button = ft.IconButton(ft.Icons.FOLDER_OPEN, tooltip="Sfoglia", on_click=lambda e: browse(source))
    dest_button = ft.IconButton(ft.Icons.FOLDER_OPEN, tooltip="Sfoglia", on_click=lambda e: browse(dest))
    page.add(ft.Row([ft.Icon(ft.Icons.MOVIE_CREATION, color=SEED, size=34), ft.Text("MDO Tools", size=25, weight=ft.FontWeight.BOLD), ft.Text(VERSION, color="#AABDC5")]), ft.Row([ft.Container(nav, border_radius=18), ft.VerticalDivider(width=10), ft.Column([heading, description, ft.Container(ft.Column([ft.Row([source, source_button]), ft.Row([dest, dest_button]), ft.Row([run, ft.OutlinedButton("Interrompi", icon=ft.Icons.STOP, on_click=lambda e: stop.set())])], spacing=18), bgcolor=CARD, padding=24, border_radius=22), ft.Container(ft.Column([status, bar, log], spacing=14), bgcolor=CARD, padding=24, border_radius=22)], expand=True, scroll=ft.ScrollMode.AUTO)], expand=True, vertical_alignment=ft.CrossAxisAlignment.START))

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
    print("Self-test OK")

if __name__ == "__main__":
    if "--self-test" in sys.argv:
        self_test()
    else:
        ft.app(target=main)
