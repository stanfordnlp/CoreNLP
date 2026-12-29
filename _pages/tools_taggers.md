---
layout: default
title: Taggers and Classifiers
keywords: taggers, classifiers, part of speech, named entities
permalink: '/tools_taggers.html'
nav_order: 2
parent: Additional Tools
has_children: true
---

# Taggers and Classifiers

These tools use machine learning to label words or whole texts. In the pipeline, the taggers are the [pos](pos.md) and [ner](ner.md) annotators.

| If you want | Use |
| :---------- | :-- |
| the part of speech of each word | the [POS Tagger](tools_pos_tagger.md) |
| the names of people, places, organizations, and so on | the [Named Entity Recognizer](tools_crf_ner.md) |
| to train a model to label words in some other way | the [Named Entity Recognizer](tools_crf_ner.md), which can be trained on any labels |
| to train a model to label whole texts, or other items | the [Classifier](tools_classifier.md) |

To find names from a list rather than with a model, see the [regexner](regexner.md) annotator.
