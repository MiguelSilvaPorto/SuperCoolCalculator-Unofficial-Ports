#!/usr/bin/env python3
"""Build the calculated fallback sounds of the 1.7.10 port (namespace scc_fx).

Minecraft 1.7.10 has no amethyst, bell, beacon or mace sounds and no note block chime.
No Mojang file is copied: every sound below is synthesised from sine partials (or a
falling tone plus noise for the smash) and encoded as Ogg Vorbis with an ffmpeg already
installed on the computer. Nothing is downloaded.

Examples:
    python docs/research/tools/make_sounds.py --ffmpeg /path/to/ffmpeg
    python docs/research/tools/make_sounds.py --list
"""

from __future__ import annotations

import argparse
import math
import os
import random
import shutil
import struct
import subprocess
import sys
import tempfile
import wave

RATE = 44100
TARGET = os.path.join(
    "versions", "1.7.10", "src", "main", "resources", "assets", "scc_fx", "sounds"
)


def partials(duration, tones, attack=0.004, noise=0.0, noise_decay=18.0):
    """Sine partials (frequency, amplitude, decay) plus optional deterministic noise."""
    samples = []
    rng = random.Random(7319)
    length = int(duration * RATE)
    for index in range(length):
        t = index / float(RATE)
        env = min(1.0, t / attack) if attack > 0 else 1.0
        value = 0.0
        for frequency, amplitude, decay in tones:
            value += amplitude * math.exp(-decay * t) * math.sin(2.0 * math.pi * frequency * t)
        if noise > 0.0:
            value += noise * rng.uniform(-1.0, 1.0) * math.exp(-noise_decay * t)
        samples.append(value * env)
    return samples


def falling(duration, start_hz, end_hz, amplitude, decay, noise, noise_decay, attack=0.003):
    """Noise burst with a sine tone falling from start_hz to end_hz."""
    samples = []
    rng = random.Random(9241)
    length = int(duration * RATE)
    phase = 0.0
    for index in range(length):
        t = index / float(RATE)
        ratio = min(1.0, t / max(0.001, duration))
        frequency = start_hz + (end_hz - start_hz) * ratio
        phase += 2.0 * math.pi * frequency / RATE
        env = min(1.0, t / attack) if attack > 0 else 1.0
        value = amplitude * math.exp(-decay * t) * math.sin(phase)
        if noise > 0.0:
            value += noise * rng.uniform(-1.0, 1.0) * math.exp(-noise_decay * t)
        samples.append(value * env)
    return samples


def normalise(samples, peak=0.85, fade_ms=12):
    high = max(abs(value) for value in samples) or 1.0
    scale = peak / high
    out = [value * scale for value in samples]
    fade = min(len(out), int(RATE * fade_ms / 1000.0))
    for i in range(fade):
        out[len(out) - 1 - i] *= i / float(max(1, fade))
    return out


def build(name):
    if name == "amethyst_chime":
        return partials(0.55, [(1318.5, 0.5, 6.5), (1975.5, 0.32, 8.0), (2637.0, 0.18, 10.0)])
    if name == "amethyst_resonate":
        return partials(
            0.9, [(523.25, 0.35, 3.2), (784.0, 0.28, 4.0), (1046.5, 0.22, 4.8), (1568.0, 0.12, 6.0)]
        )
    if name == "amethyst_hit":
        return partials(0.18, [(1760.0, 0.5, 28.0), (2637.0, 0.3, 34.0), (3520.0, 0.18, 42.0)])
    if name == "amethyst_cluster_break":
        return partials(
            0.35,
            [
                (880.0, 0.4, 9.0),
                (1320.0, 0.35, 11.0),
                (1980.0, 0.28, 13.0),
                (2640.0, 0.2, 16.0),
                (3520.0, 0.12, 20.0),
            ],
            noise=0.08,
            noise_decay=20.0,
        )
    if name == "note_chime":
        return partials(
            0.9, [(523.25, 0.25, 3.2), (1046.5, 0.5, 4.5), (2093.0, 0.22, 6.0), (3140.0, 0.1, 8.0)]
        )
    if name == "bell_resonate":
        return partials(
            1.6,
            [
                (440.0, 0.42, 2.2),
                (880.0, 0.25, 3.0),
                (1174.66, 0.18, 3.5),
                (1760.0, 0.12, 4.5),
                (2640.0, 0.07, 6.0),
            ],
            attack=0.002,
        )
    if name == "beacon_select":
        return partials(
            0.65, [(659.25, 0.4, 5.0), (987.77, 0.32, 6.0), (1318.5, 0.22, 7.0)], attack=0.008
        )
    if name == "beacon_activate":
        return partials(
            1.5,
            [(440.0, 0.38, 2.2), (659.25, 0.28, 2.5), (880.0, 0.22, 2.8), (1318.5, 0.12, 3.5)],
            attack=0.03,
        )
    if name == "beacon_deactivate":
        return partials(
            1.4,
            [(440.0, 0.36, 2.5), (329.63, 0.28, 2.8), (220.0, 0.2, 3.2)],
            attack=0.01,
        )
    if name == "smash_ground":
        return falling(0.55, 140.0, 35.0, 0.55, 4.0, 0.65, 9.0)
    if name == "anchor_deplete":
        return falling(0.8, 320.0, 90.0, 0.4, 3.0, 0.25, 6.0)
    raise KeyError(name)


SOUNDS = [
    "amethyst_chime",
    "amethyst_resonate",
    "amethyst_hit",
    "amethyst_cluster_break",
    "note_chime",
    "bell_resonate",
    "beacon_select",
    "beacon_activate",
    "beacon_deactivate",
    "smash_ground",
    "anchor_deplete",
]


def write_wav(path, samples):
    with wave.open(path, "wb") as out:
        out.setnchannels(1)
        out.setsampwidth(2)
        out.setframerate(RATE)
        frames = bytearray()
        for value in samples:
            clipped = max(-1.0, min(1.0, value))
            frames.extend(struct.pack("<h", int(round(clipped * 32767))))
        out.writeframes(bytes(frames))


def encode(ffmpeg, wav_path, ogg_path):
    subprocess.run(
        [ffmpeg, "-y", "-loglevel", "error", "-i", wav_path, "-c:a", "libvorbis", "-q:a", "4", ogg_path],
        check=True,
    )


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--ffmpeg", default="ffmpeg", help="ffmpeg executable with libvorbis")
    parser.add_argument("--out", default=TARGET, help="output sounds folder")
    parser.add_argument("--list", action="store_true", help="print the sound names and exit")
    args = parser.parse_args(argv)
    if args.list:
        for sound in SOUNDS:
            print(sound)
        return 0
    ffmpeg = shutil.which(args.ffmpeg) or args.ffmpeg
    if not ffmpeg or not os.path.exists(ffmpeg):
        print("No ogg encoder (ffmpeg) found; use the closest 1.7.10 game sound instead.", file=sys.stderr)
        return 2
    os.makedirs(args.out, exist_ok=True)
    with tempfile.TemporaryDirectory() as temp:
        for sound in SOUNDS:
            wav_path = os.path.join(temp, sound + ".wav")
            ogg_path = os.path.join(args.out, sound + ".ogg")
            write_wav(wav_path, normalise(build(sound)))
            encode(ffmpeg, wav_path, ogg_path)
            print(ogg_path)
    return 0


if __name__ == "__main__":
    sys.exit(main())
