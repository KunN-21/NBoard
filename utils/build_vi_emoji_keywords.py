"""
Builds app/src/main/assets/ime/dict/emoji_vi.txt.

Usage: python build_vi_emoji_keywords.py ANNOTATIONS ANNOTATIONS_DERIVED EMOJI_LIST OUTPUT

ANNOTATIONS, ANNOTATIONS_DERIVED: common/annotations/vi.xml and common/annotationsDerived/vi.xml of
https://github.com/unicode-org/cldr/tree/release-45
EMOJI_LIST: app/src/main/assets/ime/media/emoji/root.txt

Each line of the output is a Vietnamese keyword, a tab and its emojis separated by spaces, best match first. A keyword
starts with "=" if it is the short name of its first emoji, which is then also suggested while typing.
"""
import sys
import unicodedata
import xml.etree.ElementTree as ET

VARIATION_SELECTOR = "\ufe0f"
# Names that nearly always mean something else in a sentence, such as "bằng" (by) for the equals sign.
AMBIGUOUS_NAMES = {"bằng", "tất", "dù", "người", "hành", "kiến"}


def main(annotations, derived, emoji_list, output):
    # CLDR leaves out the variation selectors. Lines with a tab are skin tones of the emoji above.
    with open(emoji_list, encoding="utf-8") as f:
        emojis = {
            line.split(";")[0].replace(VARIATION_SELECTOR, ""): line.split(";")[0]
            for line in f if ";" in line and line[0] not in "#\t"
        }
    names, keywords, flags = {}, {}, set()
    for path in (annotations, derived):
        for node in ET.parse(path).iter("annotation"):
            emoji = emojis.get(node.get("cp"))
            if emoji is None:
                continue
            text = unicodedata.normalize("NFC", node.text).lower()
            if node.get("type") == "tts":
                names[emoji] = text.removeprefix("cờ: ")
                if text != names[emoji]:
                    flags.add(emoji)
            else:
                keywords[emoji] = {word.strip() for word in text.split("|")}

    matches = {}
    for order, emoji in enumerate(emojis.values()):
        name = names.get(emoji, "")
        for keyword in keywords.get(emoji, set()) | {name}:
            if len(keyword) < 2 or not any(c.isalpha() for c in keyword):
                continue
            # "áo" is a shirt before it is Austria.
            rank = (emoji in flags, name != keyword, not name.startswith(keyword + " "), f" {keyword} " not in f" {name} ", len(name.split()))
            matches.setdefault(keyword, []).append((rank, order, emoji))
    with open(output, "w", encoding="utf-8", newline="\n") as f:
        for keyword in sorted(matches):
            found = [emoji for _, _, emoji in sorted(matches[keyword])]
            words = keyword.count(" ") + 1
            is_name = names.get(found[0]) == keyword and keyword not in AMBIGUOUS_NAMES and \
                (words == 2 or words == 1 and found[0] not in flags)
            f.write(("=" if is_name else "") + keyword + "\t" + " ".join(found) + "\n")


if __name__ == "__main__":
    main(*sys.argv[1:])
