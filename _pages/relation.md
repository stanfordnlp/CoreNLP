---
layout: page
title: RelationExtractorAnnotator
keywords: relation
permalink: '/relation.html'
nav_order: 6
parent: Full List Of Annotators
grand_parent: Pipeline
---

## Description

Stanford relation extractor is a Java implementation to find relations between two entities. The current relation extraction model is trained on the relation types (except the 'kill' relation) and data from the paper Roth and Yih, Global inference for entity and relation identification via a linear programming formulation, 2007, except instead of using the gold NER tags, we used the NER tags predicted by Stanford NER classifier to improve generalization. The default model predicts relations <tt>Live\_In</tt>, <tt>Located\_In</tt>, <tt>OrgBased\_In</tt>, <tt>Work\_For</tt>, and <tt>None</tt>. 

| Property name | Annotator class name | Generated Annotation |
| --- | --- | --- |
| relation | RelationExtractorAnnotator | MachineReadingAnnotations.RelationMentionsAnnotation | 

The results are saved in the `MachineReadingAnnotations.RelationMentionsAnnotation` of each sentence, which is a list of [`RelationMention`](https://javadoc.io/doc/edu.stanford.nlp/stanford-corenlp/latest/edu/stanford/nlp/ie/machinereading/structure/RelationMention.html).

The algorithm and features are described in the paper below. The code was mostly written by Mihai Surdeanu, David McClosky, Mason R. Smith, and Andrey Gusev, and modified by Sonal Gupta. We have [the performance of the model](https://downloads.cs.stanford.edu/nlp/software/RothCoNLL04Performance_pipelineNER_nokillRel.txt) using the NER tags predicted by our NER classifier.

> Mihai Surdeanu, David McClosky, Mason R. Smith, Andrey Gusev, and Christopher D. Manning. 2011. [Customizing an Information Extraction System to a New Domain](https://aclanthology.org/W11-0902/). In *Proceedings of the ACL 2011 Workshop on Relational Models of Semantics*.

## Training And Specifying Your Own Model

If you want to train your own model, see [the properties file `roth.properties`](https://github.com/stanfordnlp/CoreNLP/tree/main/src/edu/stanford/nlp/ie/machinereading/domains/roth/roth.properties) for an example. The description of the flags is in the file. You can run the code as:

```bash
java -cp "*" edu.stanford.nlp.ie.machinereading.MachineReading --arguments roth.properties
```

The easiest way to train your own model on a different dataset is to have the data formatted in the same way as Roth and Yih's data, more specifically [like this](https://cogcomp.seas.upenn.edu/Data/ER/conll04.corp). You can use the same properties file after changing the `trainPath`. Set `trainUsePipelineNER` to `true` if you want to use NER tags produced by the Stanford NER toolkit.

Once you train your model, you can specify your trained model in the Stanford CoreNLP pipeline with the property `relation.model`, using the value given to the flag `serializedRelationExtractorPath`.

The relation extractor was first released on October 29, 2014.
