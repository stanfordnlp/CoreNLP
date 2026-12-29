---
layout: default
title: Parsers
keywords: parsers, parsing, constituency, dependency
permalink: '/tools_parsers.html'
nav_order: 1
parent: Additional Tools
has_children: true
---

# Parsers

There are two main kinds of parser. Constituency parsers build a tree of the phrases in a sentence. Dependency parsers connect each word to the word it modifies. In the pipeline, these are the [parse](parse.md) and [depparse](depparse.md) annotators.

| If you want | Use |
| :---------- | :-- |
| dependencies, without needing constituency trees | the [Dependency Parser](tools_nndep.md), which is faster than getting dependencies from trees |
| to train a new dependency parser model | the [PyTorch Dependency Parser](pytorch-depparse.md) |
| constituency trees, as fast and accurately as possible | the [Shift Reduce Parser](tools_srparser.md). The English models are in the English (extra) models jar |
| constituency trees, with no extra download for English | the [Lexicalized Parser](tools_lex_parser.md), which is the default for the `parse` annotator in English |
| only the parser, without the rest of CoreNLP | the [Standalone Parser](parser-standalone.md) |
| a graph of the objects in a description of an image | the [Scenegraph Parser](tools_scenegraph.md) |

The page on [Stanford Dependencies](stanford_dependencies.md) explains the dependencies which the parsers produce, and how to convert trees to dependencies. The [tag sets](tagsets.md) page explains the labels in the trees.
