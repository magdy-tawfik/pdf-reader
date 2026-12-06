import os, sys
from PIL import Image, ImageDraw, ImageFont

try:
    from PIL import features
    HAVE_RAQM = features.check('raqm')
except Exception:
    HAVE_RAQM = False

RESHAPER = None
if not HAVE_RAQM:
    try:
        import arabic_reshaper
        from bidi.algorithm import get_display
        RESHAPER = (arabic_reshaper, get_display)
    except Exception:
        RESHAPER = None

HERE = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(HERE, 'assets')
OUT = os.path.join(HERE, 'samples')
os.makedirs(OUT, exist_ok=True)

W, H = 1240, 1754

BOOKS = [
    dict(title=['ألف ليلة', 'وليلة'], sub='حكايات الشرق', bg=(58, 34, 22), accent=(214, 168, 84), pages=6,
         body='كان يا ما كان، في قديم الزمان، وسالف العصر والأوان، ملك من الملوك اسمه شاه زمان، وكان له ابنان، '
              'الأكبر اسمه شاهريار، والأصغر اسمه شاهزمان. وكانا ملكين عادلين، يحكمان بلادهما بالعدل والرحمة، '
              'ويسعيان في مصالح الرعية.'),
    dict(title=['ديوان', 'المتنبي'], sub='شعر عربي', bg=(30, 52, 60), accent=(212, 176, 110), pages=5,
         body='على قدر أهل العزم تأتي العزائم، وتأتي على قدر الكرام المكارم. وتعظم في عين الصغير صغارها، '
              'وتصغر في عين العظيم العظائم. ولا يشتري العبد الثناء بماله، ولا يرتجى النجح إلا من الحليم.'),
    dict(title=['رحلة', 'ابن بطوطة'], sub='في بلاد الغرب', bg=(72, 40, 34), accent=(226, 186, 118), pages=4,
         body='خرجت من طنجة سنة سبع وعشرين وسبعمائة، وأنا يومئذ ابن اثنتين وعشرين سنة، وقد جمعت همّي على '
              'زيارة الأمصار، ورياضة الأقطار، والاستعانة بالله في ذلك.'),
]

PAGE_TEXT = [
    'الحديث في هذا الكتاب يأتي على نسق يسهل على القارئ المتابعة، والفصول متقاربة الحجم حتى لا يملّ من القراءة.',
    'وكان مما حكي أن الصبر مفتاح الفرج، وأن من سار على الدرب وصل، وأن الكتاب خير جليس في الزمان.',
    'وقد قيل قديماً إن العقل السليم في الجسم السليم، وإن طلب العلم فريضة على كل من يقدر عليه.',
    'ثم إن الحديث يطول ويقصر بحسب الحال، وما أجمل أن يجد القارئ كتاباً يحبه في يديه وقت فراغه.',
    'وهنا تنتهي الصفحة، وتشرع التي بعدها في حديث جديد، والسلام على من اتبع الهدى.',
]


def font(name, size):
    return ImageFont.truetype(os.path.join(ASSETS, name), size)


def draw_ar(d, xy, text, f, fill, anchor='mm'):
    if HAVE_RAQM:
        d.text(xy, text, font=f, fill=fill, anchor=anchor, direction='rtl', language='ar')
    elif RESHAPER:
        r, bidi = RESHAPER
        d.text(xy, bidi(r.reshape(text)), font=f, fill=fill, anchor=anchor)
    else:
        d.text(xy, text, font=f, fill=fill, anchor=anchor)


def cover(b):
    img = Image.new('RGB', (W, H), b['bg'])
    d = ImageDraw.Draw(img)
    # soft vignette gradient
    for y in range(H):
        k = int(26 * (y / H))
        d.line([(0, y), (W, y)], fill=tuple(min(255, c + k) for c in b['bg']))
    # gold frame
    m = 90
    d.rectangle([m, m, W - m, H - m], outline=b['accent'], width=4)
    d.rectangle([m + 18, m + 18, W - m - 18, H - m - 18], outline=tuple(
        int(c * 0.55 + b['bg'][i] * 0.45) for i, c in enumerate(b['accent'])), width=2)
    # ornaments
    d.ellipse([W // 2 - 70, 330, W // 2 + 70, 470], outline=b['accent'], width=3)
    d.ellipse([W // 2 - 46, 354, W // 2 + 46, 446], outline=b['accent'], width=2)
    # title
    ft = font('Amiri-Bold.ttf', 132)
    y = 620
    for line in b['title']:
        draw_ar(d, (W // 2, y), line, ft, (245, 232, 208))
        y += 165
    # rule
    d.line([(W // 2 - 170, y + 20), (W // 2 + 170, y + 20)], fill=b['accent'], width=3)
    fs = font('Tajawal-Medium.ttf', 46)
    draw_ar(d, (W // 2, y + 110), b['sub'], fs, b['accent'])
    # bottom flourish
    d.ellipse([W // 2 - 10, H - 300, W // 2 + 10, H - 280], fill=b['accent'])
    d.line([(W // 2 - 140, H - 290), (W // 2 - 30, H - 290)], fill=b['accent'], width=2)
    d.line([(W // 2 + 30, H - 290), (W // 2 + 140, H - 290)], fill=b['accent'], width=2)
    return img


def page(b, n, total):
    img = Image.new('RGB', (W, H), (250, 245, 233))
    d = ImageDraw.Draw(img)
    ft = font('Amiri-Bold.ttf', 58)
    draw_ar(d, (W - 120, 150), b['title'][0], ft, (74, 46, 30), anchor='rm')
    d.line([(120, 210), (W - 120, 210)], fill=(198, 164, 108), width=2)
    fb = font('Tajawal-Regular.ttf', 42)
    txt = b['body'] if n == 1 else PAGE_TEXT[(n - 1) % len(PAGE_TEXT)]
    words = txt.split()
    lines, cur = [], ''
    for w in words:
        t = (cur + ' ' + w).strip()
        if d.textlength(t, font=fb) > W - 240:
            lines.append(cur)
            cur = w
        else:
            cur = t
    if cur:
        lines.append(cur)
    y = 300
    for ln in lines:
        draw_ar(d, (W - 120, y), ln, fb, (58, 44, 34), anchor='rm')
        y += 74
    draw_ar(d, (W // 2, H - 110), str(n), font('Tajawal-Regular.ttf', 34), (140, 116, 92))
    return img


for i, b in enumerate(BOOKS, start=1):
    pages = [cover(b)] + [page(b, n, b['pages']) for n in range(1, b['pages'])]
    path = os.path.join(OUT, '%d.pdf' % i)
    pages[0].save(path, 'PDF', resolution=150.0, save_all=True, append_images=pages[1:])
    print(path, os.path.getsize(path))
print('raqm=%s reshaper=%s' % (HAVE_RAQM, bool(RESHAPER)))
