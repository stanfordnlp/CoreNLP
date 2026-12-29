---
layout: default
title: Pattern Matching
keywords: patterns, pattern matching, rules, tokensregex, tregex, semgrex
permalink: '/tools_matching.html'
nav_order: 4
parent: Additional Tools
has_children: true
---

# Pattern Matching

These tools find things in text using patterns or rules which you write, rather than a trained model.

| If you want to | Use |
| :------------- | :-- |
| match sequences of words, along with their tags | [TokensRegex](tokensregex.md) |
| find dates, times, and durations | [SUTime](sutime.md), which is built with TokensRegex |
| match or edit constituency trees | [Tregex and Tsurgeon](tools_tregex.md) |
| match or edit dependency graphs | [Semgrex and Ssurgeon](tools_tregex.md) |
| learn new patterns from a few examples | [Bootstrapped surface patterns](patterns.md). This is only in older versions of CoreNLP |

To give NER labels to a list of words or phrases, see the [regexner](regexner.md) annotator.
