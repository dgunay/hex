#!/usr/bin/env python3
"""Builds app/src/main/assets/pinyin/zh.pinyin, Labs › Keyboard › Pinyin's word list.

Sources, both Apache-2.0:
  - AOSP PinyinIME's rawdict_utf16_65105_freq.txt (platform/packages/inputmethods/PinyinIME, jni/data):
    65,105 Simplified words with a frequency and their pinyin, ü written v.
  - OpenCC's STCharacters.txt, STPhrases.txt and TWVariants.txt (github.com/BYVoid/OpenCC, data/dictionary):
    Simplified to Traditional, characters and the phrases whose characters convert differently together, then
    Taiwan's standard forms of a few characters (為 for 爲, 裡 for 裏), as OpenCC's s2tw does. Words stay
    Mainland words (软件 is 軟件, not Taiwan's 軟體).

Usage: build-pinyin-dictionary.py rawdict_utf16_65105_freq.txt STCharacters.txt STPhrases.txt TWVariants.txt > zh.pinyin

Each line is: simplified TAB traditional TAB frequency TAB syllables (space-separated). Traditional is empty where it
is the same as simplified; for a single character it may list several, the usual one first ("發 髮" for 发). The
frequency is the source's times ten, rounded, at least 1; characters outside GB2312 (the source's flag 1, mostly
Cantonese such as 冇 and 係) are divided by ten, so they never lead a common syllable's candidates.
"""
import sys


def table(path):
    out = {}
    with open(path, encoding="utf-8") as f:
        for line in f:
            if line.startswith("#") or "\t" not in line:
                continue
            key, values = line.rstrip("\n").split("\t", 1)
            out[key] = values.split(" ")
    return out


def traditional(word, chars, phrases, longest):
    """OpenCC's way: the longest phrase that starts here, else the character's first conversion."""
    out, i = [], 0
    while i < len(word):
        for n in range(min(longest, len(word) - i), 1, -1):
            hit = phrases.get(word[i:i + n])
            if hit:
                out.append(hit[0]); i += n
                break
        else:
            out.append(chars.get(word[i], [word[i]])[0]); i += 1
    return "".join(out)


def main(raw, st_chars, st_phrases, tw_variants):
    chars, phrases = table(st_chars), table(st_phrases)
    tw = {k: v[0] for k, v in table(tw_variants).items()}
    taiwan = lambda text: "".join(tw.get(c, c) for c in text)
    longest = max(len(k) for k in phrases)
    rows = []
    with open(raw, encoding="utf-16") as f:
        for line in f:
            parts = line.strip().lstrip("﻿").split()
            if len(parts) < 4:
                continue
            word, freq, flag, syllables = parts[0], float(parts[1]), parts[2], parts[3:]
            if len(syllables) != len(word):
                continue
            weight = max(1, round(freq * 10 / (10 if flag == "1" else 1)))
            if len(word) == 1:
                trad = list(dict.fromkeys(taiwan(t) for t in chars.get(word, [word])))
                trad = "" if trad == [word] else " ".join(trad)
            else:
                t = taiwan(traditional(word, chars, phrases, longest))
                trad = "" if t == word else t
            rows.append((word, trad, weight, " ".join(syllables)))
    rows.sort(key=lambda r: (-r[2], r[3], r[0]))
    out = sys.stdout
    out.write("# Labs › Keyboard › Pinyin: AOSP PinyinIME's word list (Apache-2.0) with OpenCC's Traditional forms\n")
    out.write("# (Apache-2.0). Built by android/scripts/build-pinyin-dictionary.py; see its header for the format.\n")
    out.write("# Copyright (c) 2009, The Android Open Source Project. Copyright (c) Carbo Kuo and OpenCC\n")
    out.write("# contributors. Licensed under the Apache License, Version 2.0: https://www.apache.org/licenses/LICENSE-2.0\n")
    for word, trad, weight, syllables in rows:
        out.write(f"{word}\t{trad}\t{weight}\t{syllables}\n")


if __name__ == "__main__":
    if len(sys.argv) != 5:
        sys.exit(__doc__)
    main(*sys.argv[1:])
