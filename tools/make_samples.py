"""Draws the sample invoice PDFs. Usage: python3 tools/make_samples.py (needs reportlab, pillow, numpy, pdftoppm)."""
import io
import pathlib
import subprocess
import tempfile

import numpy as np
from PIL import Image, ImageFilter
from reportlab.lib.colors import HexColor, black, white
from reportlab.lib.pagesizes import A4, letter
from reportlab.lib.utils import ImageReader
from reportlab.pdfgen import canvas

OUT = pathlib.Path(__file__).resolve().parent.parent / "src/main/resources/samples"
BILL_TO = ["Larkfield Manufacturing Inc.", "Accounts Payable", "1200 Foundry Road, Columbus, OH 43215"]


def money(v):
    return f"{v:,.2f}"


def modern(name, color, vendor, address, tax_id, number, date, po, lines, account, extra=(), period=None, tax=0.08):
    """Coloured header, full table, tax shown separately."""
    w, h = letter
    c = canvas.Canvas(str(OUT / name), pagesize=letter)
    c.setFillColor(HexColor(color)); c.rect(0, h - 92, w, 92, stroke=0, fill=1)
    c.setFillColor(white); c.setFont("Helvetica-Bold", 19); c.drawString(48, h - 46, vendor)
    c.setFont("Helvetica", 9); c.drawString(48, h - 64, address); c.drawString(48, h - 78, f"Tax ID: {tax_id}")
    c.setFillColor(black); c.setFont("Helvetica-Bold", 24); c.drawString(48, h - 136, "INVOICE")
    y = h - 166
    for label, value in [("Invoice No:", number), ("Invoice Date:", date), ("PO Number:", po), ("Service Period:", period), ("Terms:", "Net 30")]:
        if not value: continue
        c.setFont("Helvetica-Bold", 10); c.drawString(48, y, label); c.setFont("Helvetica", 10); c.drawString(138, y, value); y -= 16
    y -= 12; c.setFont("Helvetica-Bold", 10); c.drawString(48, y, "Bill to"); c.setFont("Helvetica", 10)
    for row in BILL_TO: y -= 14; c.drawString(48, y, row)
    y -= 36; c.setFillColor(HexColor("#eef1f5")); c.rect(44, y - 6, w - 88, 20, stroke=0, fill=1); c.setFillColor(black)
    c.setFont("Helvetica-Bold", 10); c.drawString(50, y, "Description")
    c.drawRightString(372, y, "Qty"); c.drawRightString(462, y, "Unit Price"); c.drawRightString(w - 50, y, "Amount")
    c.setFont("Helvetica", 10); sub = 0
    for d, q, p in lines:
        y -= 24; c.drawString(50, y, d); c.drawRightString(372, y, str(q)); c.drawRightString(462, y, money(p)); c.drawRightString(w - 50, y, money(q * p)); sub += q * p
    y -= 16; c.line(44, y, w - 44, y); t = round(sub * tax, 2)
    for label, v, bold in [("Subtotal", sub, 0), (f"Sales Tax ({tax:.0%})", t, 0), ("Total Due", sub + t, 1)]:
        y -= 20; c.setFont("Helvetica-Bold" if bold else "Helvetica", 11 if bold else 10)
        c.drawRightString(462, y, label); c.drawRightString(w - 50, y, "$" + money(v))
    y -= 48; c.setFont("Helvetica-Bold", 10); c.drawString(48, y, "Payment details"); c.setFont("Helvetica", 10)
    y -= 16; c.drawString(48, y, f"Account No: {account}")
    for row in extra: y -= 16; c.drawString(48, y, row)
    c.save()


def plain(path, vendor, address, tax_id, number, date, lines, account):
    """A typewriter-style invoice on A4 with no PO reference."""
    w, h = A4
    c = canvas.Canvas(str(path), pagesize=A4)
    c.setFont("Courier-Bold", 17); c.drawString(56, h - 70, vendor)
    c.setFont("Courier", 10); c.drawString(56, h - 88, address); c.drawString(56, h - 102, f"Tax ID: {tax_id}")
    c.setFont("Courier-Bold", 12); c.drawString(56, h - 140, f"Invoice No: {number}"); c.drawString(56, h - 158, f"Date: {date}")
    c.setFont("Courier", 10); c.drawString(56, h - 188, "To: " + BILL_TO[0]); c.drawString(56, h - 202, "    " + BILL_TO[2])
    y = h - 244; c.setFont("Courier-Bold", 10); c.drawString(56, y, "Item"); c.drawRightString(350, y, "Qty"); c.drawRightString(440, y, "Price"); c.drawRightString(w - 56, y, "Amount")
    c.line(56, y - 6, w - 56, y - 6); c.setFont("Courier", 10); sub = 0
    for d, q, p in lines:
        y -= 26; c.drawString(56, y, d); c.drawRightString(350, y, str(q)); c.drawRightString(440, y, money(p)); c.drawRightString(w - 56, y, money(q * p)); sub += q * p
    t = round(sub * .08, 2); c.line(56, y - 12, w - 56, y - 12); y -= 12
    for label, v in [("Subtotal", sub), ("Sales Tax", t), ("TOTAL DUE", sub + t)]:
        y -= 20; c.drawRightString(440, y, label); c.drawRightString(w - 56, y, "$" + money(v))
    y -= 50; c.drawString(56, y, f"Account No: {account}"); c.drawString(56, y - 16, "Payment within 30 days. Thank you.")
    c.save()


def scan(source, target):
    """Turns a PDF into what an office scanner produces: a tilted, grainy picture with no text inside."""
    with tempfile.TemporaryDirectory() as tmp:
        subprocess.run(["pdftoppm", "-r", "200", "-gray", "-png", str(source), f"{tmp}/p"], check=True)
        page = Image.open(next(pathlib.Path(tmp).glob("*.png"))).convert("L")
    page = page.rotate(1.1, resample=Image.BICUBIC, fillcolor=250).filter(ImageFilter.GaussianBlur(0.6))
    pixels = np.asarray(page, dtype=np.float32)
    shade = np.linspace(0, 16, pixels.shape[1])[None, :]
    noise = np.random.default_rng(7).normal(0, 7, pixels.shape)
    page = Image.fromarray(np.clip(pixels * .96 - shade + noise, 0, 255).astype("uint8"))
    jpg = io.BytesIO(); page.save(jpg, "JPEG", quality=70); jpg.seek(0)
    c = canvas.Canvas(str(target), pagesize=A4); c.drawImage(ImageReader(jpg), 0, 0, *A4); c.save()


def messy(name):
    w, h = letter
    c = canvas.Canvas(str(OUT / name), pagesize=letter)
    c.setFont("Times-BoldItalic", 24); c.drawString(60, h - 80, "Harbor Print & Signage")
    c.setFont("Times-Roman", 11); c.drawString(60, h - 98, "88 Quay Street, Baltimore, MD 21230    Tax ID: 59-6620418")
    c.drawRightString(w - 60, h - 140, "Date: December 12, 2026")
    for i, row in enumerate(["Hello,", "Please find below our charge for the lobby work completed last week,", "under your order ref PO-2026-0160."]): c.drawString(60, h - 180 - 18 * i, row)
    c.setFont("Times-Bold", 12); c.drawString(60, h - 262, "Illuminated lobby sign, supplied and installed"); c.drawRightString(w - 60, h - 262, "$3,942.00")
    c.line(60, h - 276, w - 60, h - 276); c.drawString(60, h - 296, "Total payable"); c.drawRightString(w - 60, h - 296, "$3,942.00")
    c.setFont("Times-Italic", 11); c.drawString(60, h - 316, "Price includes 8% sales tax.")
    c.setFont("Times-Roman", 11); c.drawString(60, h - 360, "Please pay to account no. 3308 5521 7740. Many thanks, Dana at Harbor"); c.save()


OUT.mkdir(parents=True, exist_ok=True)
modern("clean.pdf", "#1f4e79", "Northgate Office Supplies", "410 Commerce Blvd, Dayton, OH 45402", "84-2917365", "NGS-20881", "2026-12-08", "PO-2026-0101",
       [("Ergonomic office chair", 10, 245), ("Height adjustable desk", 4, 450)], "4410 8827 1093")
bright = ("#7a3e12", "Brightline Facilities Group", "77 Mason Avenue, Cleveland, OH 44114", "36-7719204")
modern("split-over.pdf", *bright, "BFG-3398", "14 Dec 2026", "PO-2026-0142",
       [("Flooring and finishing", 1, 7500), ("After-hours labour surcharge", 1, 1500)], "7702 1145 8830", ["Final stage of third floor refit."])
cobalt = ("#243b6b", "Cobalt Cloud Hosting", "500 Datacenter Way, Ashburn, VA 20147", "47-3381562")
modern("resend.pdf", *cobalt, "CC-5548", "Dec 19, 2026", "PO-2026-0077", [("Managed cloud hosting", 1, 4800)], "9921 0047 3316", period="November 2026")
modern("recurring.pdf", *cobalt, "CC-5590", "Dec 30, 2026", "PO-2026-0077", [("Managed cloud hosting", 1, 4800)], "9921 0047 3316", period="December 2026")
modern("bank-change.pdf", "#14532d", "Meridian Freight Logistics", "9 Railyard Court, Joliet, IL 60432", "22-9054871", "MFL-88213", "2026-12-17", "PO-2026-0163",
       [("Full truckload freight Chicago to Dallas", 4, 2150)], "8827 6610 0452", ["Our banking details have changed. Please update your records and use the account above."])
with tempfile.NamedTemporaryFile(suffix=".pdf") as tmp:
    plain(tmp.name, "Harbor Print and Signage", "88 Quay Street, Baltimore, MD 21230", "59-6620418", "HP-0719", "10 Dec 2026",
          [("Retractable trade show banner", 12, 185), ("Display stand", 4, 240)], "3308 5521 7740")
    scan(tmp.name, OUT / "scan-no-po.pdf")
messy("messy.pdf")
