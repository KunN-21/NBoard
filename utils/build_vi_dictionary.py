"""
Builds app/src/main/assets/ime/dict/vi.txt.

Usage: python build_vi_dictionary.py LEIPZIG_SENTENCES TATOEBA_SENTENCES OUTPUT

LEIPZIG_SENTENCES: vie_news_2022_1M-sentences.txt, https://wortschatz.uni-leipzig.de/en/download/Vietnamese
TATOEBA_SENTENCES: vie_sentences.tsv, unpacked from https://downloads.tatoeba.org/exports/per_language/vie/

Each line of the output is a word, its frequency (1 to 254, logarithmic) and the words that often follow it. The words
come from Leipzig, their frequencies and the following words are the average of both sources.
"""
import collections
import math
import re
import sys
import unicodedata

MIN_WORD_COUNT = 10
# Words that are rare in the news need evidence from everyday sentences.
MIN_RARE_NEWS_COUNT = 3
MIN_RARE_SPEECH_COUNT = 3
MAX_TYPO_SHARE = 0.02
MIN_PAIR_COUNT = 8
# Tatoeba is far smaller than Leipzig.
MIN_SPEECH_PAIR_COUNT = 2
MIN_PAIR_SHARE = 0.005
# As many as the keyboard suggests at once.
MAX_FOLLOWERS = 15
# Words without marks that are nearly always capitalized in both sources are foreign names, such as "Kong".
MAX_CAPITALIZED = 0.95

# The same syllables as in TelexEngine, but only with the marks and the final consonants they need.
ONSET = "(?:n?gh(?=[eêi])|ng|nh|ch|gi|kh|ph|th|tr|qu|[bcdđghklmnpqrstvx])?"
NUCLEUS = "(?:o[ae]|u[êy]|[aeêioôơuưy])"
CLOSED_NUCLEUS = "(?:uyê|iê|yê|oă|oo|u[âô]|ươ|[ăâ])"
OPEN_NUCLEUS = "(?:iêu|yêu|oa[ioy]|oeo|uây|uêu|uôi|ươi|ươu|uy[au]|a[iouy]|â[uy]|eo|êu|i[au]|[oôơ]i|u[aơiu]|ư[aiu])"
CODA = "(?:ch|ng|nh|[cmnpt])"
SYLLABLE = re.compile(f"{ONSET}(?:{NUCLEUS}{CODA}?|{CLOSED_NUCLEUS}{CODA}|{OPEN_NUCLEUS}|ăk)")
TONES = "\u0300\u0301\u0303\u0309\u0323"
RUN = re.compile(r"[^\W\d_]+(?: +[^\W\d_]+)*")

VULGAR = set("địt đụ đéo lồn cặc buồi đĩ lìn nứng".split())
NOT_SUGGESTED = VULGAR | set("điếm đít cứt đái phò dâm hiếp".split())


# Everyday words that the news hardly uses, chosen by hand.
EVERYDAY = set("""
    quẳng hử què tẹo nốc cớm bợm phệ rận dóc ẻo chằn rặn quèn xổng vố thó khướt phỉnh quạo chõ mèm hừ quắc toẹt sún đớp
    chấy háu xị véo gí xoàng huênh ớ tỏng úi mớm bỡn dởm chổng sổng gâu sàm rền ém quặt nhíp xìu chùy ọe sậy xồm tẹt
    nhặng hèm méc thè tuốc bốp bép oách nhuốc ưỡn nhón nhéo quăn khịt táy oẳn rống sởn chúi bựa phịch chòng rùi hẵng
""".split())
def split_tone(word):
    decomposed = unicodedata.normalize("NFD", word)
    tone = "".join(c for c in decomposed if c in TONES)
    return unicodedata.normalize("NFC", "".join(c for c in decomposed if c not in TONES)), tone


def spelling(word, cache={}):
    """The word with its tone placed like in "hóa", or None if it is no Vietnamese syllable."""
    if word not in cache:
        base, tone = split_tone(word)
        valid = len(tone) <= 1 and SYLLABLE.fullmatch(base)
        if valid and re.search("(?:[cptk]|ch)$", base) and tone not in ("\u0301", "\u0323"):
            valid = False
        if valid and tone and re.search("(?:oa|oe|(?<!q)uy)$", base):
            word = unicodedata.normalize("NFC", base[:-1] + tone + base[-1])
        cache[word] = result = word if valid else None
        return result
    return cache[word]


def runs(lines):
    """The words of each stretch of text without punctuation, with None for anything that is no syllable."""
    seen = set()
    for line in lines:
        original = unicodedata.normalize("NFC", line.strip())
        line = original.lower()
        # A repeated sentence would otherwise count many times.
        if line in seen or "http" in line or "www" in line:
            continue
        seen.add(line)
        for run in RUN.findall(original):
            yield [(spelling(word.lower()), word[0].isupper()) for word in run.split()]


def count(lines):
    words, capitalized, pairs = collections.Counter(), collections.Counter(), collections.defaultdict(collections.Counter)
    for run in runs(lines):
        words.update(word for word, _ in run if word)
        capitalized.update(word for word, is_capitalized in run if word and is_capitalized)
        for (first, _), (second, _) in zip(run, run[1:]):
            if first and second and first != second:
                pairs[first][second] += 1
    return words, capitalized, pairs


def main(leipzig, tatoeba, output):
    with open(leipzig, encoding="utf-8") as file:
        words, capitalized, news_pairs = count(line.split("\t", 1)[1] for line in file)
    with open(tatoeba, encoding="utf-8") as file:
        speech, speech_capitalized, speech_pairs = count(line.split("\t", 2)[2] for line in file)
    total, speech_total = sum(words.values()), sum(speech.values())
    shares = {word: (n / total + speech[word] / speech_total) / 2 for word, n in words.items()}
    # "qúa" and "quá" are one word, of which only the usual spelling counts.
    usual = {}
    for word in sorted(shares, key=lambda word: (shares[word], word)):
        usual[split_tone(word)] = word

    def is_known(word):
        base, tone = split_tone(word)
        if word in VULGAR or usual[base, tone] != word:
            return False
        if word.isascii() and capitalized[word] > words[word] * MAX_CAPITALIZED \
                and speech_capitalized[word] >= speech[word] * MAX_CAPITALIZED:
            return False
        if words[word] >= MIN_WORD_COUNT or word in EVERYDAY:
            return True
        # "chổ" is a typo of "chỗ".
        twin = usual.get((base, {"\u0309": "\u0303", "\u0303": "\u0309"}.get(tone)))
        return words[word] >= MIN_RARE_NEWS_COUNT and speech[word] >= MIN_RARE_SPEECH_COUNT \
            and not word.isascii() and not (twin and shares[word] < shares[twin] * MAX_TYPO_SHARE)

    known = {word: share for word, share in shares.items() if is_known(word)}

    def followers(word):
        likely = collections.Counter()
        for pairs, min_count in ((news_pairs[word], MIN_PAIR_COUNT), (speech_pairs[word], MIN_SPEECH_PAIR_COUNT)):
            pair_total = sum(pairs.values())
            for follower, n in pairs.items():
                if n >= min_count and n >= pair_total * MIN_PAIR_SHARE and follower in known:
                    likely[follower] += n / pair_total
        return [follower for follower, _ in likely.most_common() if follower not in NOT_SUGGESTED][:MAX_FOLLOWERS]

    with open(output, "w", encoding="utf-8", newline="\n") as file:
        for word, share in sorted(known.items(), key=lambda item: (-item[1], item[0])):
            # The inverse of logProbability() in NBoardSuggestionEngine.
            frequency = min(254, max(1, round(250 + (math.log(share) + 4.6) / 0.048)))
            file.write(" ".join([word, str(frequency), *followers(word)]) + "\n")


if __name__ == "__main__":
    main(*sys.argv[1:])
