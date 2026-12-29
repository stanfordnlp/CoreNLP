---
layout: page
title: Tokenizer
keywords: tokenizer, PTBTokenizer, DocumentPreprocessor, sentence splitting
permalink: '/tools_tokenizer.html'
nav_order: 1
toc: true
parent: Tokenizers and Segmenters
grand_parent: Additional Tools
---

## About

A tokenizer divides text into a sequence of tokens, which roughly correspond to "words".
The English tokenizer is a class called `PTBTokenizer`. This is what the [tokenize](tokenize.md) annotator
uses, but it can also be used by itself, either from the command line or from Java code.

It was initially designed to largely mimic [Penn Treebank 3](https://catalog.ldc.upenn.edu/LDC99T42) (PTB)
tokenization, hence its name, though over time it has gained quite a few options and a fair amount of Unicode
support, including emoji. Its defaults now follow the
Universal Dependencies treebanks rather than the PTB. It works well for text in most languages which put spaces between words.

There are related tokenizers for other languages, such as `FrenchTokenizer` and `SpanishTokenizer`.
For languages which are written without spaces between words, see the [segmenter](tools_segmenter.md) instead.

`PTBTokenizer` is a fast, deterministic tokenizer, implemented as a finite automaton produced by
[JFlex](https://jflex.de/). It uses some quite good heuristics, so it can usually decide when single quotes are parts of
words, when periods do and don't imply sentence boundaries, etc. Being a compiled automaton limits how much of its behavior can be
changed at runtime, but it makes it very fast: in 2018, version 3.9.1 tokenized about 4.5 million tokens per second
of newswire text in memory on a 2.7 GHz laptop.

`PTBTokenizer` was developed by Christopher Manning, Tim Grow, Teg Grenager, Jenny Finkel, and John Bauer.

## Command line usage

The basic operation is to convert a plain text file into a sequence of tokens, which are printed out one per line.
Suppose `sample.txt` contains this line:

```
"Oh, no," she's saying, "our $400 blender can't handle something this hard!"
```

The flag `-preserveLines` keeps the line breaks of the input instead of printing one token per line:

```bash
java -cp "*" edu.stanford.nlp.process.PTBTokenizer -preserveLines sample.txt
```

```
" Oh , no , " she 's saying , " our $ 400 blender ca n't handle something this hard ! "
```

The input can be one or more files, gzipped files, or URLs. If there are no filenames, the tokenizer reads from stdin.

| Flag | Description |
| --- | --- |
| -encoding charset | The character encoding. The default is utf-8 |
| -preserveLines | Keep the input line breaks rather than printing one token per line |
| -oneLinePerElement | Print the tokens of an element space-separated on one line. An "element" is either an XML element matched by `-parseInside` or else the entire contents of a file |
| -blankLineAfterFiles | Print a blank line after each file |
| -parseInside regex | Only tokenize the text inside the SGML or XML elements whose names match the regex. The matching is done with regular expressions, not an XML parser, but it works well for simple markup such as LDC corpora. For English Gigaword, for example, the regex you probably want is `"HEADLINE|P"` |
| -filter regex | Delete any token which the regex matches in its entirety |
| -lowerCase | Lowercase the tokens, using English conventions |
| -dump | Print out everything about each token |
| -options string | The tokenizer options, such as `"americanize=true,ptb3Escaping=true"`. These are the same as [the `tokenize.options` of the annotator](tokenize.md) |
| -fileList | Treat the files on the command line as lists of files to process, one per line. The output is sent to stdout |
| -ioFileList | Treat the files on the command line as lists of files to process, with an input file and an output file on each line, separated by whitespace. If there is no output file, `.tok` is added to the name of the input file |
| -untok | Make a best effort attempt at undoing the tokenization. It does not join tokens over newlines |
| -help | Print some usage information |

The older PTB style of tokens, with quotes turned into <code>&#96;&#96;</code> and <code>&#39;&#39;</code>, is available with `-options ptb3Escaping=true`.

## Splitting sentences

A sentence ends when a sentence-ending character (., !, or ?) is found which is not grouped with other
characters into a token, such as for an abbreviation or number. The sentence may still include a few
tokens after that, such as quotes and brackets. In a pipeline, the sentences are split as part of
[tokenize](ssplit.md). From the command line, `DocumentPreprocessor` tokenizes text and prints one sentence per line:

```bash
java -cp "*" edu.stanford.nlp.process.DocumentPreprocessor news.txt
```

For example, this text

```
Another ex-Golden Stater, Paul Stankowski from Oxnard, is contending
for a berth on the U.S. Ryder Cup team after winning his first PGA Tour
event last year. H.J. Heinz Company said it completed the sale of its Ore-Ida frozen-food
business to McCain Foods Ltd. for about $500 million.
```

is turned into two sentences:

```
Another ex-Golden Stater , Paul Stankowski from Oxnard , is contending for a berth on the U.S. Ryder Cup team after winning his first PGA Tour event last year .
H.J. Heinz Company said it completed the sale of its Ore - Ida frozen - food business to McCain Foods Ltd. for about $ 500 million .
```

The flag `-help` lists its options. In particular, `-tokenizerOptions` takes the same options as `-options` above, and
`-sentenceDelimiter newline` is for text which already has one sentence per line.

## API usage

This example uses `DocumentPreprocessor` to get one sentence at a time, and `PTBTokenizer` to get one token at a time:

```java
import java.io.FileReader;
import java.io.IOException;
import java.util.List;

import edu.stanford.nlp.ling.CoreLabel;
import edu.stanford.nlp.ling.HasWord;
import edu.stanford.nlp.process.CoreLabelTokenFactory;
import edu.stanford.nlp.process.DocumentPreprocessor;
import edu.stanford.nlp.process.PTBTokenizer;

public class TokenizerDemo {

  public static void main(String[] args) throws IOException {
    for (String arg : args) {
      // option #1: by sentence
      DocumentPreprocessor dp = new DocumentPreprocessor(arg);
      for (List<HasWord> sentence : dp) {
        System.out.println(sentence);
      }
      // option #2: by token
      PTBTokenizer<CoreLabel> ptbt = new PTBTokenizer<>(new FileReader(arg),
              new CoreLabelTokenFactory(), "");
      while (ptbt.hasNext()) {
        CoreLabel label = ptbt.next();
        System.out.println(label);
      }
    }
  }
}
```

The tokenizer options go in the last argument of the constructor. There are also factory methods, such as
`PTBTokenizer.factory(new CoreLabelTokenFactory(), "americanize=true")`, for code which needs a `TokenizerFactory`.
There is more information in the javadoc for
[PTBTokenizer](https://javadoc.io/doc/edu.stanford.nlp/stanford-corenlp/latest/edu/stanford/nlp/process/PTBTokenizer.html) and
[DocumentPreprocessor](https://javadoc.io/doc/edu.stanford.nlp/stanford-corenlp/latest/edu/stanford/nlp/process/DocumentPreprocessor.html).
