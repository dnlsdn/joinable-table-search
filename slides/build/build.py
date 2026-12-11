"""Build the deck (D7) from slides/fabio.md, gioia.md, daniel.md.

Writes slides/joinable-table-search.pptx (with speaker notes) and
slides/joinable-table-search.pdf (from a copy without notes). Needs Node.js with pptxgenjs
installed here (`npm install` in slides/build) and LibreOffice (`soffice`) for the PDF.
If Microsoft PowerPoint is installed on a Mac, its fonts (Calibri) are given to LibreOffice
so that the PDF looks like the pptx.

The figures of the deck (slides/build/fig/) are committed. To redraw them from the results
(needs data/work/stats from `jts stats`, see figures.py), add --figures.

Usage: uv run python slides/build/build.py [--figures]
"""

import os
import subprocess
import sys
import tempfile
from pathlib import Path

HERE = Path(__file__).resolve().parent
SLIDES = HERE.parent
DECK = SLIDES / "joinable-table-search.pptx"
PDF = SLIDES / "joinable-table-search.pdf"
OFFICE_FONTS = Path("/Applications/Microsoft PowerPoint.app/Contents/Resources/DFonts")


def node(out: Path, notes: bool) -> None:
    env = dict(os.environ, OUT=str(out))
    if not notes:
        env["NONOTES"] = "1"
    subprocess.run(["node", str(HERE / "deck.js")], env=env, check=True)


def pdf(pptx: Path, outdir: Path) -> None:
    env = dict(os.environ)
    if OFFICE_FONTS.is_dir():
        conf = outdir / "fonts.conf"
        conf.write_text(
            '<?xml version="1.0"?><!DOCTYPE fontconfig SYSTEM "fonts.dtd"><fontconfig>'
            f"<dir>{OFFICE_FONTS}</dir><dir>/System/Library/Fonts</dir><dir>/Library/Fonts</dir>"
            f"<cachedir>{outdir / 'fc-cache'}</cachedir></fontconfig>",
            encoding="utf-8",
        )
        env["FONTCONFIG_FILE"] = str(conf)
    subprocess.run(
        ["soffice", "--headless", "--convert-to", "pdf", "--outdir", str(outdir), str(pptx)],
        env=env, check=True, capture_output=True,
    )


def main() -> int:
    if "--figures" in sys.argv[1:]:
        subprocess.run([sys.executable, str(HERE / "figures.py")], check=True)
    node(DECK, notes=True)
    with tempfile.TemporaryDirectory() as tmp:
        tmpdir = Path(tmp)
        still = tmpdir / DECK.name
        node(still, notes=False)
        pdf(still, tmpdir)
        (tmpdir / PDF.name).replace(PDF)
    for f in (DECK, PDF):
        print(f"{f.stat().st_size // 1024:>6} KB  {f.relative_to(SLIDES.parent)}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
