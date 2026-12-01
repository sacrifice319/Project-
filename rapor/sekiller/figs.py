import sys, numpy as np
sys.path.insert(0, sys.argv[1])
import matplotlib; matplotlib.use("Agg")
import matplotlib.pyplot as plt
from matplotlib.colors import ListedColormap
from matplotlib.patches import Patch, FancyArrow
from yangin_sim.data import synthetic_fuel
from yangin_sim.engine import Sim, Weather
from yangin_sim.strategies import NAMES
plt.rcParams.update({"font.family": "Liberation Serif", "font.size": 10})

r, ws, hm = 6, 20, 15
fuel = synthetic_fuel(seed=r); rng = np.random.default_rng(1000 + r)
while True:
    y, x = int(rng.integers(5, 55)), int(rng.integers(5, 91))
    if fuel[y, x] in (2, 3): break
wd = float(rng.integers(0, 360))
print("ignite", y, x, "wind dir", wd)

# category image: 0 su,1 yanmaz,2 orman,3 otlak,4 yanıyor,5 yandı, 6 açılan hat
COL = ["#7fb3d5", "#c9c3b8", "#4f8a4b", "#b5cf7a", "#f39c12", "#3b2f2f", "#22b3c9"]
cmap = ListedColormap(COL)

def frame(sim, used=None):
    img = sim.fuel.astype(int).copy()
    if used is not None:
        for k, l in enumerate(sim.lines):
            if used[k]: img[l.mask & (sim.state == 0)] = 6
    img[sim.state == 2] = 5
    img[sim.state == 1] = 4
    return img

def zone_grid(ax, sim, labels=False):
    h, w = sim.h, sim.w
    for i in range(1, 4): ax.axvline(i * w / 4 - .5, color="white", lw=.6, alpha=.8)
    for j in range(1, 3): ax.axhline(j * h / 3 - .5, color="white", lw=.6, alpha=.8)
    if labels:
        for j in range(3):
            for i in range(4):
                ax.text(i * w / 4 + 2, j * h / 3 + 4, "ABCD"[i] + str(j + 1), color="white", fontsize=9, weight="bold",
                        bbox=dict(boxstyle="round,pad=0.15", fc="black", alpha=.35, lw=0))

def wind_arrow(ax, sim):
    a = np.radians(wd); dx, dy = np.sin(a), -np.cos(a)
    cx, cy = sim.w - 10, sim.h - 7
    ax.annotate("", xy=(cx + 5 * dx, cy + 5 * dy), xytext=(cx - 5 * dx, cy - 5 * dy),
                arrowprops=dict(arrowstyle="-|>", color="black", lw=1.5))
    ax.text(cx, cy - 6.5, "rüzgâr", ha="center", fontsize=8, bbox=dict(boxstyle="round,pad=0.15", fc="white", alpha=.75, lw=0))

# ---- Şekil 2: arazi ve hat düzeni
sim = Sim(fuel, Weather(wd, ws, hm), strategy=0, seed=r)
img = sim.fuel.astype(int).copy()
allm = np.zeros_like(sim.fuel, bool)
for l in sim.lines: allm |= l.mask
img[allm & (sim.fuel > 1)] = 6
fig, ax = plt.subplots(figsize=(6.3, 4.1), dpi=200)
ax.imshow(img, cmap=cmap, vmin=0, vmax=6, interpolation="nearest")
zone_grid(ax, sim, labels=True)
ax.plot(x, y, marker="*", color="red", ms=12, mec="black", mew=.6)
wind_arrow(ax, sim)
ax.set_xticks([]); ax.set_yticks([])
leg = [Patch(color=COL[2], label="Orman"), Patch(color=COL[3], label="Otlak"), Patch(color=COL[1], label="Yanmaz (yol, çıplak alan)"),
       Patch(color=COL[0], label="Su"), Patch(color=COL[6], label="Su hattı (2 hücre)"),
       plt.Line2D([], [], marker="*", color="red", ls="", ms=10, mec="black", label="Tutuşma noktası")]
ax.legend(handles=leg, loc="upper center", bbox_to_anchor=(.5, -.02), ncol=3, frameon=False, fontsize=8.5)
fig.tight_layout(); fig.savefig("sekil2_arazi.png", bbox_inches="tight"); plt.close(fig)

# ---- Şekil 3: aynı senaryoda 4 stratejinin son durumu
fig, axs = plt.subplots(2, 2, figsize=(6.6, 4.6), dpi=200)
for ax, s in zip(axs.flat, NAMES):
    sim = Sim(fuel, Weather(wd, ws, hm), strategy=s, seed=r); sim.ignite(y, x)
    used = np.zeros(len(sim.lines), bool)
    while sim.t < 600 and sim.burning:
        sim.step(); used |= sim.on > 0
    m = sim.metrics()
    ax.imshow(frame(sim, used), cmap=cmap, vmin=0, vmax=6, interpolation="nearest")
    zone_grid(ax, sim)
    ax.plot(x, y, marker="*", color="red", ms=8, mec="black", mew=.5)
    ax.set_xticks([]); ax.set_yticks([])
    ax.set_title(f"{NAMES[s]}: yanan %{m['burnt_pct']:.1f}, {m['zones_hit']} bölge, su {m['water']:.0f}".replace(".", ","), fontsize=9)
    print(NAMES[s], m)
wind_arrow(axs.flat[0], sim)
leg = [Patch(color=COL[5], label="Yanmış alan"), Patch(color=COL[6], label="Açılan hat"),
       Patch(color=COL[2], label="Orman"), Patch(color=COL[3], label="Otlak")]
fig.legend(handles=leg, loc="lower center", ncol=4, frameon=False, fontsize=8.5)
fig.tight_layout(rect=(0, .05, 1, 1), h_pad=1.6); fig.savefig("sekil3_stratejiler.png", bbox_inches="tight"); plt.close(fig)
