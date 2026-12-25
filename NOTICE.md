# NOTICE

NBoard is based on FlorisBoard v0.5.2 (https://github.com/florisboard/florisboard/tree/v0.5.2), commit `2e82060251897226c0739b9f52d1d051b02305fb`.

FlorisBoard is Copyright (C) The FlorisBoard Contributors and is licensed under the Apache License, Version 2.0. See `LICENSE`.

NBoard changed many of the original files: Vietnamese Telex, suggestions and auto-correction, stickers, notes, text shortcuts, clipboard and theme. It also removed files it does not use. The NBoard Contributors hold the copyright of these changes, under the same license.

Vietnamese dictionary (vi.txt)
Leipzig Corpora Collection, Leipzig University, vie_news_2022_1M: https://wortschatz.uni-leipzig.de/en/download/Vietnamese
License: CC BY 4.0, https://creativecommons.org/licenses/by/4.0/
D. Goldhahn, T. Eckart and U. Quasthoff, 2012, Building Large Monolingual Dictionaries at the Leipzig Corpora Collection: From 100 to 200 Languages (LREC 2012).
Changes: NBoard counted and filtered the words and next-word pairs with utils/build_vi_dictionary.py.

Word frequencies and next-word pairs in vi.txt
Counted from the Vietnamese sentences of Tatoeba (https://tatoeba.org), written by the Tatoeba contributors: https://tatoeba.org/en/downloads

License: CC BY 2.0 FR, https://creativecommons.org/licenses/by/2.0/fr/

Changes: NBoard counted the words and next-word pairs with utils/build_vi_dictionary.py. It contains no sentences.

Vietnamese emoji keywords (emoji_vi.txt)
Unicode CLDR 45, common/annotations/vi.xml and common/annotationsDerived/vi.xml: https://github.com/unicode-org/cldr/tree/release-45
License: Unicode License v3, below.
Changes: NBoard sorted the emojis by keyword with utils/build_vi_emoji_keywords.py.

UNICODE LICENSE V3

COPYRIGHT AND PERMISSION NOTICE

Copyright © 2004-2024 Unicode, Inc.

NOTICE TO USER: Carefully read the following legal agreement. BY
DOWNLOADING, INSTALLING, COPYING OR OTHERWISE USING DATA FILES, AND/OR
SOFTWARE, YOU UNEQUIVOCALLY ACCEPT, AND AGREE TO BE BOUND BY, ALL OF THE
TERMS AND CONDITIONS OF THIS AGREEMENT. IF YOU DO NOT AGREE, DO NOT
DOWNLOAD, INSTALL, COPY, DISTRIBUTE OR USE THE DATA FILES OR SOFTWARE.

Permission is hereby granted, free of charge, to any person obtaining a
copy of data files and any associated documentation (the "Data Files") or
software and any associated documentation (the "Software") to deal in the
Data Files or Software without restriction, including without limitation
the rights to use, copy, modify, merge, publish, distribute, and/or sell
copies of the Data Files or Software, and to permit persons to whom the
Data Files or Software are furnished to do so, provided that either (a)
this copyright and permission notice appear with all copies of the Data
Files or Software, or (b) this copyright and permission notice appear in
associated Documentation.

THE DATA FILES AND SOFTWARE ARE PROVIDED "AS IS", WITHOUT WARRANTY OF ANY
KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF
MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT OF
THIRD PARTY RIGHTS.

IN NO EVENT SHALL THE COPYRIGHT HOLDER OR HOLDERS INCLUDED IN THIS NOTICE
BE LIABLE FOR ANY CLAIM, OR ANY SPECIAL INDIRECT OR CONSEQUENTIAL DAMAGES,
OR ANY DAMAGES WHATSOEVER RESULTING FROM LOSS OF USE, DATA OR PROFITS,
WHETHER IN AN ACTION OF CONTRACT, NEGLIGENCE OR OTHER TORTIOUS ACTION,
ARISING OUT OF OR IN CONNECTION WITH THE USE OR PERFORMANCE OF THE DATA
FILES OR SOFTWARE.

Except as contained in this notice, the name of a copyright holder shall
not be used in advertising or otherwise to promote the sale, use or other
dealings in these Data Files or Software without prior written
authorization of the copyright holder.

SPDX-License-Identifier: Unicode-3.0
