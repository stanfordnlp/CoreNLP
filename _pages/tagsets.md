---
layout: page
title: Tag Sets
keywords: tag sets, tagset, part of speech, constituency, phrasal categories, treebank
permalink: '/tagsets.html'
nav_order: 3.5
toc: true
parent: Resources
---

The part-of-speech tags and the phrasal categories in constituency trees depend on the language. They come from the treebanks used to train the models, so for the most part they were decided by the producers of the treebanks, not by us.

The tags in a constituency tree are usually the ones assigned by the part-of-speech tagger. For several languages, these are [Universal Dependencies](https://universaldependencies.org/u/pos/) (UD) tags, even though the phrases come from a treebank which originally had its own tags.

| Language | Part-of-speech tags | Phrasal categories |
| :------- | :------------------ | :----------------- |
| [Arabic](#arabic) | Augmented Bies | Penn Arabic Treebank |
| [Chinese](#chinese) | Penn Chinese Treebank | Penn Chinese Treebank |
| [English](#english) | Penn Treebank | Penn Treebank |
| [French](#french) | UD (GSD) | French Treebank |
| [German](#german) | UD (GSD) | NEGRA |
| [Hungarian](#hungarian) | UD (Szeged) | Szeged Treebank, from SPMRL 2014 |
| [Italian](#italian) | UD (ISDT and VIT) | Turin University Treebank |
| [Spanish](#spanish) | UD (AnCora) | AnCora, with additions |

See the pages on [part-of-speech tagging](pos.md), [constituency parsing](parse.md), and [dependency parsing](depparse.md) for how to run each annotator.

## Universal Dependencies tags

French, German, Hungarian, Italian, and Spanish use the 17 [universal part-of-speech tags](https://universaldependencies.org/u/pos/):

| Tag | Description | Tag | Description |
| :-- | :---------- | :-- | :---------- |
| ADJ | adjective | PART | particle |
| ADP | adposition | PRON | pronoun |
| ADV | adverb | PROPN | proper noun |
| AUX | auxiliary | PUNCT | punctuation |
| CCONJ | coordinating conjunction | SCONJ | subordinating conjunction |
| DET | determiner | SYM | symbol |
| INTJ | interjection | VERB | verb |
| NOUN | noun | X | other |
| NUM | numeral | | |

## English

**Tags:** the Penn Treebank tags, as described in the [tagging guidelines](https://repository.upenn.edu/cis_reports/570/).

| Tag | Description | Tag | Description |
| :-- | :---------- | :-- | :---------- |
| CC | coordinating conjunction | PRP$ | possessive pronoun |
| CD | cardinal number | RB | adverb |
| DT | determiner | RBR | comparative adverb |
| EX | existential "there" | RBS | superlative adverb |
| FW | foreign word | RP | particle |
| IN | preposition or subordinating conjunction | SYM | symbol |
| JJ | adjective | TO | to |
| JJR | comparative adjective | UH | interjection |
| JJS | superlative adjective | VB | verb, base form |
| LS | list item marker | VBD | verb, past tense |
| MD | modal verb | VBG | verb, gerund or present participle |
| NN | singular or mass noun | VBN | verb, past participle |
| NNS | plural noun | VBP | verb, present tense, not third person singular |
| NNP | singular proper noun | VBZ | verb, present tense, third person singular |
| NNPS | plural proper noun | WDT | wh-determiner |
| PDT | predeterminer | WP | wh-pronoun |
| POS | possessive ending | WP$ | possessive wh-pronoun |
| PRP | personal pronoun | WRB | wh-adverb |

These are the tags for punctuation and currency:

| Tag | Description | Examples |
| :-- | :---------- | :------- |
| `.` | end of a sentence | `.` `?` `!` |
| `,` | comma | `,` |
| `:` | colon, semicolon, dash, or ellipsis | `:` `;` `--` `...` |
| ``` `` ``` | opening quote, single or double | `“` `‘` `"` `'` ``` `` ``` `` ` `` |
| `''` | closing quote, single or double | `”` `’` `"` `'` `''` |
| `-LRB-` | opening bracket of any kind | `(` `[` `{` |
| `-RRB-` | closing bracket of any kind | `)` `]` `}` |
| `$` | currency symbol | `$` `US$` `£` |

The quote tags come from the way the original treebank wrote quotes, with `` ` `` and ``` `` ``` for opening quotes and `'` and `''` for closing quotes. This is why a backtick by itself is tagged ``` `` ```, even where it is not a quote. For the straight quotes `"` and `'`, the tag depends on which side of the quoted text they are on.

The tagger also uses a few tags from newer treebanks, as described in these [supplementary guidelines](https://catalog.ldc.upenn.edu/docs/LDC2011T03/treebank/english-translation-treebank-guidelines.pdf):

| Tag | Description | Examples |
| :-- | :---------- | :------- |
| HYPH | hyphen inside a word which was split | `-` in "well - known" |
| NFP | extra or decorative punctuation, and emoticons | `***` `:)` |
| ADD | web or email address | `www.example.com` |
| AFX | prefix or suffix written as a separate word | "over" in "over priced" |
| GW | part of a word which was split by mistake | "may" in "may be", meaning "maybe" |

These three tables have all of the tags which the default English tagger uses. Two others which you may see in treebanks are `#`, for the pound sign in the original Penn Treebank, and XX, for unfinished words and other unknown material in some of the newer ones.

**Phrases:** the Penn Treebank categories, as described in the [bracketing guidelines](https://repository.upenn.edu/cis_reports/1021/), along with NML for the parts of a noun phrase, as described in [this addendum](https://www.cis.upenn.edu/~bies/bioie/TBguidelines-addendum.pdf). For an overview, see [the article on the Penn Treebank](https://aclanthology.org/J93-2004/).

| Category | Description |
| :------- | :---------- |
| S | declarative clause |
| SBAR | clause introduced by a subordinating conjunction |
| SBARQ | direct question introduced by a wh-word or wh-phrase |
| SINV | declarative sentence with subject-auxiliary inversion |
| SQ | yes/no question, or the main clause of a wh-question |
| ADJP | adjective phrase |
| ADVP | adverb phrase |
| CONJP | multi-word conjunction |
| FRAG | fragment |
| INTJ | interjection |
| LST | list marker |
| NAC | not a constituent, used inside some noun phrases |
| NML | nominal modifier or other part of a noun phrase |
| NP | noun phrase |
| NX | head of some complex noun phrases |
| PP | prepositional phrase |
| PRN | parenthetical |
| PRT | particle |
| QP | quantifier phrase, inside a noun phrase |
| RRC | reduced relative clause |
| UCP | coordination of unlike categories |
| VP | verb phrase |
| WHADJP | wh-adjective phrase |
| WHADVP | wh-adverb phrase |
| WHNP | wh-noun phrase |
| WHPP | wh-prepositional phrase |
| X | unknown or uncertain |

## Arabic

**Tags:** an "augmented Bies" tag set, based on the Penn Treebank tags. Tags which start with DT, such as DTNN, are for words with the determiner "Al" (ال). See the [Arabic Parser FAQ](tools_parser_arabic_faq.md#what-pos-tag-set-does-the-parser-use) for more details, and the [annotation guidelines](https://www.ldc.upenn.edu/sites/www.ldc.upenn.edu/files/atb-pos-guidelines-v3.8.pdf) for the original morphological tags.

These are all of the tags which the Arabic tagger uses. Some of them have different meanings than in [English](#english), especially the verb tags.

| Tag | Description | Tag | Description |
| :-- | :---------- | :-- | :---------- |
| ADJ_NUM | ordinal number | NNS | plural or dual noun |
| CC | coordinating conjunction | NOUN_QUANT | quantifier, such as "all" or "some" |
| CD | cardinal number | PRP | personal pronoun |
| DT | determiner, including demonstratives | PRP$ | possessive pronoun |
| DTJJ | JJ with "Al" | PUNC | punctuation |
| DTJJR | JJR with "Al" | RB | adverb |
| DTNN | NN with "Al" | RP | particle, such as for negation |
| DTNNP | NNP with "Al" | UH | interjection |
| DTNNPS | NNPS with "Al" | VB | imperative verb |
| DTNNS | NNS with "Al" | VBD | perfect verb |
| IN | preposition or subordinating conjunction | VBG | noun acting as a verb (masdar) |
| JJ | adjective, whether singular or plural | VBN | passive verb, perfect or imperfect |
| JJR | comparative adjective | VBP | imperfect verb, including the future |
| NN | singular or mass noun | VN | adjective acting as a verb, such as a participle |
| NNP | singular proper noun | WP | relative pronoun |
| NNPS | plural or dual proper noun | WRB | relative adverb |

**Phrases:** the categories in the [Penn Arabic Treebank guidelines](https://www.ldc.upenn.edu/sites/www.ldc.upenn.edu/files/penn-arabic-tb-guidelines-v4.95.pdf), which mostly have the same meanings as in [English](#english): S, SBAR, SBARQ, SQ, FRAG, NP, VP, PP, ADVP, ADJP, PRT, WHNP, WHADVP, WHPP, CONJP, PRN, NAC, UCP, LST, and X.

## Chinese

**Tags:** the 33 Penn Chinese Treebank tags, as described in the [tagging guidelines](https://repository.upenn.edu/ircs_reports/38).

| Tag | Description | Tag | Description |
| :-- | :---------- | :-- | :---------- |
| AD | adverb | M | measure word |
| AS | aspect marker | MSP | other particle |
| BA | 把 in a ba-construction | NN | common noun |
| CC | coordinating conjunction | NR | proper noun |
| CD | cardinal number | NT | temporal noun |
| CS | subordinating conjunction | OD | ordinal number |
| DEC | 的 in a relative clause | ON | onomatopoeia |
| DEG | associative 的 | P | preposition, other than 把 and 被 |
| DER | 得 in V-de constructions | PN | pronoun |
| DEV | 地 before a verb | PU | punctuation |
| DT | determiner | SB | 被 in a short bei-construction |
| ETC | 等 or 等等 | SP | sentence-final particle |
| FW | foreign word | VA | predicative adjective |
| IJ | interjection | VC | copula |
| JJ | noun modifier other than a noun | VE | 有 as the main verb |
| LB | 被 in a long bei-construction | VV | other verb |
| LC | localizer | | |

**Phrases:** the Penn Chinese Treebank categories, as described in the [bracketing guidelines](https://repository.upenn.edu/ircs_reports/39).

| Category | Description |
| :------- | :---------- |
| IP | simple clause |
| CP | clause headed by a complementizer |
| ADJP | adjective phrase |
| ADVP | adverb phrase |
| CLP | classifier phrase |
| DNP | phrase formed with 的 (DEG), modifying a noun phrase |
| DP | determiner phrase |
| DVP | phrase formed with 地 (DEV), modifying a verb phrase |
| FRAG | fragment |
| LCP | localizer phrase |
| LST | list marker |
| NP | noun phrase |
| PP | prepositional phrase |
| PRN | parenthetical |
| QP | quantifier phrase |
| UCP | coordination of unlike categories |
| VP | verb phrase |
| VCD | coordinated verb compound |
| VCP | verb compound of a verb and a copula |
| VNV | verb compound of the form A-not-A or A-one-A |
| VPT | potential form, V-de-R or V-bu-R |
| VRD | verb resultative compound |
| VSB | verb compound of a modifier and a head |

## French

**Tags:** [universal tags](#universal-dependencies-tags).

**Phrases:** the categories of the [French Treebank](http://www.llf.cnrs.fr/Gens/Abeille/French-Treebank-fr.php). The version we use has the preprocessing described by [Crabbé and Candito (2008)](https://hal.archives-ouvertes.fr/hal-00341093).

| Category | Description |
| :------- | :---------- |
| SENT | sentence |
| Sint | clause inside of a sentence |
| Srel | relative clause |
| Ssub | subordinate clause |
| AP | adjective phrase |
| AdP | adverb phrase |
| COORD | coordinated phrase |
| NP | noun phrase |
| PP | prepositional phrase |
| VN | verbal nucleus |
| VPinf | infinitive phrase |
| VPpart | participial phrase |

Categories which start with MW, such as MWN or MWADV, are multi-word expressions.

## German

**Tags:** [universal tags](#universal-dependencies-tags). The German taggers in older releases used the [Stuttgart-Tübingen Tag Set](http://www.ims.uni-stuttgart.de/forschung/ressourcen/lexika/TagSets/stts-table.html) (STTS) instead.

**Phrases:** the categories of the [NEGRA corpus](http://www.coli.uni-saarland.de/projects/sfb378/negra-corpus/). There is a [list with examples](https://nats-www.informatik.uni-hamburg.de/bin/view/CDG/NegraCorpusNodes).

| Category | Description |
| :------- | :---------- |
| S | sentence |
| AA | superlative phrase with "am" |
| AP | adjective phrase |
| AVP | adverb phrase |
| CH | chunk |
| DL | discourse level constituent |
| ISU | idiosyncratic unit |
| MPN | multi-word proper noun |
| MTA | multi-token adjective |
| NM | multi-token number |
| NP | noun phrase |
| PP | adpositional phrase |
| QL | quasi-language |
| VP | non-finite verb phrase |
| VZ | infinitive with "zu" |

Coordinated phrases have their own categories: CAC (adpositions), CAP, CAVP, CCP (complementizers), CNP, CPP, CS, CVP, CVZ, and CO for coordination of unlike categories.

## Hungarian

**Tags:** [universal tags](#universal-dependencies-tags).

**Phrases:** the categories of the [Szeged Treebank](https://rgai.inf.u-szeged.hu/node/113), as used in the [SPMRL 2014 shared task](https://aclanthology.org/W14-6111/). See [below](#listing-the-tags-of-a-model) for how to get a list of them.

## Italian

**Tags:** [universal tags](#universal-dependencies-tags).

**Phrases:** the categories of the Penn Treebank version of the [Turin University Treebank](https://tutreeb.di.unito.it/treebanks.html). See [below](#listing-the-tags-of-a-model) for how to get a list of them.

## Spanish

**Tags:** [universal tags](#universal-dependencies-tags). Before CoreNLP 4.0, the Spanish tagger used [a reduced version of the AnCora tags](tools_parser_spanish_faq.md#what-tag-set-did-older-versions-use) instead.

**Phrases:** the categories of the [AnCora corpus](https://clic.ub.edu/corpus/en), as described in its [list of constituents](https://clic.ub.edu/corpus/sites/default/files/2022-02/constituents_tagset.pdf), along with several of our own. In the examples, the words in the phrase are in bold.

| Category | Description | Examples |
| :------- | :---------- | :------- |
| conj | conjunction | **No obstante,** en el mercado …<br>la fauna **y** la flora |
| gerundi | gerund | responder **atacando** |
| grup.a | adjective group | |
| grup.adv | adverb group | |
| grup.cc\* | coordinating conjunction group | **sino que** lo pongo |
| grup.cs\* | subordinating conjunction group | **mientras que** el Ibex … |
| grup.nom | noun group | un **foro en Internet** recogerá …<br>permitieron a los **mercados bursátiles europeos** dar … |
| grup.prep\* | preposition group | **a partir de** hoy<br>están **por encima de** los demás |
| grup.pron\* | pronoun group | **El mío** está … |
| grup.verb | verb group | Francfort **perdió** el 0,05%<br>las voces **empiezan a subir** de tono |
| grup.w\* | date group | en el pleno del **pasado viernes**<br>desde el **19 de mayo** por … |
| grup.z\* | numeral group | el **2,85 %** |
| inc | inserted element | El Gobierno **, apuntó Pimentel,** se …<br>Testimoni silenciós **(foto derecha)** |
| infinitiu | infinitive | permitiría **regular** actividades …<br>para no **empezar a regalar** un tiempo |
| interjeccio | interjection | **Ojalá** Aznar<br>**Bueno,** hay una … |
| morfema.pronominal | pronominal morpheme | él **se** reafirmó<br>a oír**se** con más frecuencia |
| morfema.verbal | verbal morpheme | **se** habla español |
| neg | negation | **no** sabía exactamente |
| participi | participle | espléndidamente **decorada** |
| prep | preposition | la sostuvo **con** cuidado |
| relatiu | relative pronoun (complementizer) | lo **que** iba a hacer |
| ROOT | sentence root | |
| S | clause | lo **que iba a hacer** |
| s.a | adjective phrase | un **hermoso** trabajo |
| sadv | adverbial phrase | **Al final** se realizó …<br>se comprometió **anoche** |
| sentence | main sentence | |
| sn | noun phrase | En **este sentido** …<br>por **lo que aseguró** |
| sp | prepositional phrase | … decisión tomada **por las autoridades** |
| spec | specifier | **el** término<br>**todos** los objetivos |

\* These are not in the original corpus. We added them to group the words which were part of a [multi-word expression](tools_parser_spanish_faq.md#how-did-you-modify-the-constituency-treebanks).

Words such as _oírse_ and _al_ are split before parsing, so the parser sees _oír se_ and _a el_.

## Listing the tags of a model

The shift-reduce parser models know which tags and phrasal categories they were trained with. This prints them for any of the languages:

```java
import java.util.TreeSet;

import edu.stanford.nlp.parser.common.ParserGrammar;
import edu.stanford.nlp.parser.shiftreduce.ShiftReduceParser;

public class TagSets {
  public static void main(String[] args) {
    ShiftReduceParser parser = (ShiftReduceParser) ParserGrammar.loadModel(args[0]);
    System.out.println("Tags: " + new TreeSet<>(parser.tagSet()));
    System.out.println("Phrases: " + new TreeSet<>(parser.knownStates()));
  }
}
```

For example, with the CoreNLP jars and the Italian models jar in the current directory:

```sh
java -cp "*" TagSets.java edu/stanford/nlp/models/srparser/italianSR.beam.ser.gz
```

The tag `.$$.` in the results marks the end of a sentence.
