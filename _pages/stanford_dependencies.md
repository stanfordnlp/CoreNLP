---
layout: page
title: Stanford Dependencies
keywords: stanford dependencies, universal dependencies, typed dependencies, grammatical relations, converter
permalink: '/stanford-dependencies.html'
nav_order: 21
toc: true
parent: Additional Tools
---

Starting in 2005, we developed a linguistically sound, surface-syntax oriented dependency representation for English, which came to be known as **Stanford Dependencies**. This representation was met with interest by many people, and later in 2013 we began collaborating with a broader consortium to propose **Universal Dependencies**, a similar dependency representation suitable for all languages.

## Universal Dependencies

Since version 3.5.2, the [Stanford Parser](tools_lex_parser.md) and [Stanford CoreNLP](index.md) output grammatical relations in the **Universal Dependencies** (UD) representation by default. Since version 4.0, this is UD v2. Take a look at the [Universal Dependencies documentation](https://universaldependencies.org/) for a detailed description of the representation, its set of relations, and links to dependency treebank downloads. The [v1 documentation](https://universaldependencies.org/docsv1/) describes the representation used by the versions in between. More information on the converter and the enhanced representation can be found in [this paper](https://aclanthology.org/L16-1376/).

If you have an English constituency treebank in Penn Treebank (s-expression) format in the file or directory `treebank`, you can use our code to convert it to a file of basic Universal Dependencies in [CoNLL-U format](https://universaldependencies.org/format.html) with this command:

```sh
java -mx1g edu.stanford.nlp.trees.ud.UniversalDependenciesConverter -treeFile treebank > treebank.conllu
```

## Stanford Dependencies

We also still support the original Stanford Dependencies representation, as described on this page and in the [original papers](#sd-for-english). To output relations in this representation, use the `-originalDependencies` option when running the parser, or the `-parse.originalDependencies` option when running a CoreNLP pipeline with a constituency parser.

If you are using the [neural network dependency parser](tools_nndep.md) and want to get the original Stanford Dependencies, you have to use the model trained on a corpus annotated with that representation:

```sh
-depparse.model edu/stanford/nlp/models/parser/nndep/english_SD.gz
```

The dependency code is part of the Stanford Parser and of CoreNLP. See the [download page](download.md).

## About

Stanford Dependencies provides a representation of grammatical relations between words in a sentence. They have been designed to be easily understood and effectively used by people who want to extract textual relations. Stanford Dependencies (SD) are triplets: name of the relation, governor, and dependent.

For example, here are two versions of the dependencies for the sentence _Bills on ports and immigration were submitted by Senator Brownback, Republican of Kansas_.

The standard dependencies are collapsed and propagated, so that prepositions and conjunctions become part of the relations:

```
nsubjpass(submitted, Bills)
auxpass(submitted, were)
agent(submitted, Brownback)
nn(Brownback, Senator)
appos(Brownback, Republican)
prep_of(Republican, Kansas)
prep_on(Bills, ports)
conj_and(ports, immigration)
prep_on(Bills, immigration)
```

![Standard Stanford Dependencies, collapsed and propagated](assets/images/sd-collapsed.png){: width="410" }

In the basic dependencies, each word in the sentence (except the head of the sentence) is the dependent of one other word, with no collapsing and no propagation:

```
nsubjpass(submitted, Bills)
prep(Bills, on)
pobj(on, ports)
cc(ports, and)
conj(ports, immigration)
auxpass(submitted, were)
prep(submitted, by)
pobj(by, Brownback)
nn(Brownback, Senator)
appos(Brownback, Republican)
prep(Republican, of)
pobj(of, Kansas)
```

![Basic dependencies](assets/images/sd-basic.png){: width="410" }

## SD for English

The English version of the Stanford Dependencies has been developed by Marie-Catherine de Marneffe, Bill MacCartney, and Christopher Manning. All details about the English dependencies can be found in the manual:

> Marie-Catherine de Marneffe and Christopher D. Manning. 2008. [Stanford Dependencies manual](https://downloads.cs.stanford.edu/nlp/software/dependencies_manual.pdf).

The manual contains a description of all the existing English grammatical relations in the representation. It explains the differences between the five types of representation available, and how such types of representation can be obtained. It also gives references to further discussion and use of the Stanford Dependencies.

The dependencies are produced using hand-written [`tregex`](tools_tregex.md) patterns over phrase-structure trees as described in:

> Marie-Catherine de Marneffe, Bill MacCartney, and Christopher D. Manning. 2006. [Generating Typed Dependency Parses from Phrase Structure Parses](https://aclanthology.org/L06-1260/). In _LREC 2006_.

The main ideas motivating the Stanford Dependency representation appear in this paper:

> Marie-Catherine de Marneffe and Christopher D. Manning. 2008. [The Stanford typed dependencies representation](https://aclanthology.org/W08-1301/). In _COLING 2008 Workshop on Cross-framework and Cross-domain Parser Evaluation_.

The definition of the set of dependencies has evolved a little over the years, and the particular patterns used to convert phrase structure trees to dependencies have been improved quite a bit. Hence, if you are publishing a paper using Stanford Dependencies, we really appreciate it if you could indicate precisely which version you are using. This is easily done by citing the version of the Stanford Parser code used.

In practice, the dependencies can be obtained using our software in two ways: either by using the [Stanford Parser](tools_lex_parser.md) with the `-outputFormat typedDependencies` and `-originalDependencies` options on raw text, or directly on phrase-structure trees using the `EnglishGrammaticalStructure` class available in the parser package. If you have an English constituency treebank in Penn Treebank (s-expression) format in the file or directory `treebank`, you can use our code to convert it to a file of basic Stanford Dependencies in CoNLL-X format with this command:

```sh
java -mx1g edu.stanford.nlp.trees.EnglishGrammaticalStructure -basic -keepPunct -conllx -treeFile treebank > treebank.sd
```

For English, five different variants of the dependencies are available, and different options can be used to get these. The default representation is the "CCprocessed" one, which collapses and propagates dependencies, as shown in the first example above. For more details, refer to section 5 of the manual.

Here are some examples of Stanford Dependencies representations of sentences, originating from the [Coling 2008 Workshop on Cross-Framework and Cross-Domain Parser Evaluation](http://lingo.stanford.edu/events/08/pe/): [required-wsj02.Stanford](https://downloads.cs.stanford.edu/nlp/software/stanford-dependencies/required-wsj02.Stanford), [optional-wsj02.Stanford](https://downloads.cs.stanford.edu/nlp/software/stanford-dependencies/optional-wsj02.Stanford), and [genia.stanford](https://downloads.cs.stanford.edu/nlp/software/stanford-dependencies/genia.stanford). Only the required WSJ set were hand-verified; the representations in the other two sets were automatically generated.

A corpus of English biomedical texts, with hand-corrected annotations in a slight variant of the Stanford typed dependency format, is available from [the BioInfer project](http://mars.cs.utu.fi/BioInfer/).

## SD for Chinese

Stanford Dependencies are also available for **Chinese**. The Chinese dependencies have been developed by Huihsin Tseng and Pi-Chuan Chang. A brief description of the Chinese grammatical relations can be found in [this paper](https://aclanthology.org/W09-2307/).

If you have a version of the LDC Chinese Treebank (or some other Chinese constituency treebank in Penn Treebank s-expression format) in the file or directory `treebank`, you can use our code to convert it to a file of basic Chinese Stanford Dependencies in CoNLL-X format with this command:

```sh
java -mx1g edu.stanford.nlp.trees.international.pennchinese.ChineseGrammaticalStructure -basic -keepPunct -conllx -treeFile treebank > treebank.csd
```

## Other languages

Versions of Stanford Dependencies were also developed by outside groups for a number of other languages. Two prominent examples are the [Turku Dependency Treebank](http://bionlp.utu.fi/fintreebank.html) for Finnish and the [Uppsala Persian Dependency Treebank](http://stp.lingfil.uu.se/~mojgan/UPDT.html), both of which have since been converted to Universal Dependencies, as [UD_Finnish-TDT](https://github.com/UniversalDependencies/UD_Finnish-TDT) and [UD_Persian-Seraji](https://github.com/UniversalDependencies/UD_Persian-Seraji). The [Universal Dependencies](https://universaldependencies.org/) site has treebanks for a broad range of languages, using a compatible dependency taxonomy.

## From Stanford Dependencies to Universal Dependencies

We created a gold standard dependency corpus on top of the English Web Treebank ([LDC2012T13](https://catalog.ldc.upenn.edu/LDC2012T13)), manually annotating 254,830 words with SD for English. The effort was meant to address the scarcity of both gold standard dependency corpora for English and annotated resources for parsing web text. The corpus has since been converted to Universal Dependencies, and is available as [UD_English-EWT](https://github.com/UniversalDependencies/UD_English-EWT). The original is described here:

> Natalia Silveira, Timothy Dozat, Marie-Catherine de Marneffe, Samuel R. Bowman, Miriam Connor, John Bauer, and Christopher D. Manning. 2014. [A Gold Standard Dependency Corpus for English](https://aclanthology.org/L14-1067/). In _LREC 2014_.

This annotation effort led to refinements of Stanford Dependencies. We describe changes to the standard and propose analyses for a few syntactic constructions of interest in the following paper:

> Marie-Catherine de Marneffe, Miriam Connor, Natalia Silveira, Samuel R. Bowman, Timothy Dozat, and Christopher D. Manning. 2013. [More constructions, more genres: Extending Stanford Dependencies](https://aclanthology.org/W13-3721/). In _DepLing 2013_.

An improved taxonomy to capture grammatical relations across languages, including morphologically rich ones, became the first version of Universal Dependencies:

> Marie-Catherine de Marneffe, Timothy Dozat, Natalia Silveira, Katri Haverinen, Filip Ginter, Joakim Nivre, and Christopher D. Manning. 2014. [Universal Stanford Dependencies: A cross-linguistic typology](https://aclanthology.org/L14-1045/). In _LREC 2014_.

More recent versions are described in the following papers, and online at [universaldependencies.org](https://universaldependencies.org/):

> Joakim Nivre, Marie-Catherine de Marneffe, Filip Ginter, Yoav Goldberg, Jan Hajič, Christopher D. Manning, Ryan McDonald, Slav Petrov, Sampo Pyysalo, Natalia Silveira, Reut Tsarfaty, and Daniel Zeman. 2016. [Universal Dependencies v1: A Multilingual Treebank Collection](https://aclanthology.org/L16-1262/). In _LREC 2016_.

> Sebastian Schuster and Christopher D. Manning. 2016. [Enhanced English Universal Dependencies](https://aclanthology.org/L16-1376/): An Improved Representation for Natural Language Understanding Tasks. In _LREC 2016_.

## Other parsers

While the original and canonical approach to generating the Stanford Dependencies is using the Stanford Parser, there are many other parsers which produce them, which may offer better speed or precision. Any phrase structure parser that constructs PTB style trees can be used, in addition to any trainable dependency parser. When using an alternative phrase structure parser, the Stanford Parser class `EnglishGrammaticalStructure` is used to extract dependencies from the resulting constituent parse trees. Trainable dependency parsers can produce the _basic_ Stanford Dependency representation. This is a projective variant of the Stanford Dependencies that can be transformed into the default representation, CCprocessed, using `EnglishGrammaticalStructure`.

The table below, from 2010, summarizes some methods for generating the Stanford Dependencies along with the speed and accuracy of each approach on section 22 of the Penn Treebank. All the accuracies and timings here are for SDs corresponding to Stanford Parser version 1.6.2. The tree or basic dependency output is in each case converted to CCprocessed dependencies using our `EnglishGrammaticalStructure` class, and then **evaluation is on CCprocessed dependencies**. (I.e., you cannot directly compare these numbers with results on recovering Stanford basic dependencies, which is an easier task.)

| Type | Parser | Labeled Attachment (F1) | Time (mm:ss) | Models |
| :--- | :----- | ----------------------: | -----------: | :----- |
| Constituent | [Charniak-Johnson](https://github.com/BLLIP/bllip-parser), default (T210) | 89.1 | 11:18 | |
| | Charniak-Johnson, T50 | 86.7 | 3:32 | |
| | Charniak-Johnson, T10 | 75.7 | 2:17 | |
| | [Berkeley Parser](https://github.com/slavpetrov/berkeleyparser) | 87.9 | 10:14 | [eng_sm5](http://berkeleyparser.googlecode.com/files/eng_sm5.gr) |
| | [Bikel](http://www.cis.upenn.edu/~dbikel/software.html#stat-parser) | 85.3 | 29:57 | [model data](http://www.cis.upenn.edu/~dbikel/download/dbparser/wsj-02-21.observed.gz) |
| | [Stanford](tools_lex_parser.md) (englishPCFG) | 84.2 | 11:05 | |
| Dependency | [Ensemble Malt](http://www.surdeanu.name/mihai/ensemble/index.php) ([paper](https://aclanthology.org/N10-1091/)) | 82.4 | 1:56 | [model](http://www.surdeanu.name/mihai/ensemble/models.tar.gz) |
| | [MaltParser](https://maltparser.org/), Nivre Eager, SVM poly deg:2 | 81.1 | 3:23 | [ours](http://nlp.stanford.edu/software/stanford-dependencies/nivre_eager_simkernel.mco), [MaltParser](http://maltparser.org/mco/english_parser/engmalt.poly.mco) |
| | [MaltParser](https://maltparser.org/), Nivre Eager, LibLinear | 76.2 | 0:16 | [ours](https://downloads.cs.stanford.edu/nlp/software/stanford-dependencies/nivre_eager.mco), [MaltParser](http://maltparser.org/mco/english_parser/engmalt.linear.mco) |
| | [MSTParser](https://sourceforge.net/projects/mstparser/) (Eisner) | 78.8 | 6:01 | [ours](http://nlp.stanford.edu/software/stanford-dependencies/mst-eisner.mod.gz) |
| | [RelEx](https://github.com/opencog/relex) | 48.1 | 31:38 | |
| | [Easy-First Parser](http://www.cs.bgu.ac.il/~yoavg/software/sdparser/) | | | |

The Charniak-Johnson parser includes a model for parsing English. The MaltParser site has more information about its [English models](http://maltparser.org/mco/english_parser/engmalt.html). The Bikel parser requires users to train their own model, which can be done using the included `train-from-observed` utility and the model data linked above. The RelEx package is rule-based and provides a Stanford Dependency compatibility mode.

For the dependency parsers, part-of-speech (POS) tags were generated using the [Stanford POS tagger](tools_pos_tagger.md) and the included left3words-wsj-0-18 model. Times represent the total time required to produce the dependencies including: POS tagging (if applicable), parsing, and extraction of the CCprocessed Stanford Dependency representation. Benchmarking was done on a dual CPU Intel Xeon E5520. Multithreading was disabled for the Charniak-Johnson parser, in order to obtain a per CPU-core estimate of parsing speed.

In general, all parsers were run in their default out-of-the-box configurations. But, in addition, for the Charniak-Johnson parser, the table above also shows the speed and accuracy trade-offs from varying the amount of search by setting different T values (by default T = 210). The Charniak-Johnson parser allows users to trade off parsing accuracy for speed by adjusting how liberal the system is about expanding edges after the best-first-search has found one complete parse of the sentence: it only examines T/10 times more edges in search of a better parse.

For more information about these parsing accuracy vs. speed trade-offs when generating Stanford Dependencies, see:

> Daniel Cer, Marie-Catherine de Marneffe, Daniel Jurafsky, and Christopher D. Manning. 2010. [Parsing to Stanford Dependencies: Trade-offs between speed and accuracy](https://aclanthology.org/L10-1505/). In _LREC 2010_.

## GUI

Bernard Bou developed a GUI focusing on the typed dependencies, including an editor: [GrammarScope](http://grammarscope.sourceforge.net/).

There is also a visualization of the dependencies in our [online CoreNLP demo](https://corenlp.run/), provided by [brat](https://github.com/nlplab/brat).

## Mailing lists

To ask questions about the dependencies, you can use the same mailing lists as for the parser: `parser-user@lists.stanford.edu` for questions and discussion ([join](https://mailman.stanford.edu/mailman/listinfo/parser-user) to be able to post), or `parser-support@lists.stanford.edu` to reach the maintainers.
