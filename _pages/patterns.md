---
layout: page
title: Bootstrapped surface patterns
keywords: patterns
permalink: '/patterns.html'
nav_order: 5
parent: Pattern Matching
grand_parent: Additional Tools
---

Stanford Pattern-based Information Extraction and Diagnostics (SPIED) is software for pattern-based entity extraction and visualization. It has two components:

* [Learning entities](#bootstrapped-entity-learning) from unlabeled text starting with seed sets using patterns in an iterative fashion
* [Visualizing and diagnosing](#visualization) the output from one or two systems

**The pattern learning code was removed from CoreNLP in version 4.5.10.** To use it, download one of the versions from 3.4 to 4.5.9 from [the release history](history.md). The code is still available on GitHub [at the tag for version 4.5.9](https://github.com/stanfordnlp/CoreNLP/tree/v4.5.9/src/edu/stanford/nlp/patterns).

## Bootstrapped Entity Learning

* **Input:** seed sets (that is, dictionaries) of entities for some classes and unlabeled text.
* **Output:** More entities belonging to the classes extracted from the text.
* **Algorithm:** bootstrapped pattern-based learning.

![Entities are used to label the data, then patterns are created, scored, selected, and applied, and the best new entities are added before the next iteration](assets/images/bootstrapped-learning.png){: width="500" }

For example, starting from a few diseases and treatments, it can learn more of them from posts on a medical forum:

![Seed diseases and treatments, plus unlabeled text, give more diseases and treatments](assets/images/bootstrapped-learning-example.png){: width="700" }

The pattern learning system is described in:

> Sonal Gupta and Christopher D. Manning. 2014. [Improved Pattern Learning for Bootstrapped Entity Extraction](https://aclanthology.org/W14-1611/). In *Proceedings of the Eighteenth Conference on Computational Natural Language Learning (CoNLL)*. \[[Supplementary](http://nlp.stanford.edu/pubs/gupta14evalpatterns-supplemental.pdf)\]

The code also has implementations of the baseline pattern scoring measures described in the paper.

### Configuration

There is [an example properties file](https://github.com/stanfordnlp/CoreNLP/blob/v4.5.9/data/edu/stanford/nlp/patterns/surface/example.properties), which you can use as a basis. The example data is in [the same directory](https://github.com/stanfordnlp/CoreNLP/tree/v4.5.9/data/edu/stanford/nlp/patterns/surface). Change the `DIR` variable to where you put the data. The `***` symbol in the properties file tells you which settings should be adjusted to fit your system; other ones can likely be left alone. For more details on the parameters and more parameters, see the javadoc in [the source of `GetPatternsFromDataMultiClass`](https://github.com/stanfordnlp/CoreNLP/blob/v4.5.9/src/edu/stanford/nlp/patterns/GetPatternsFromDataMultiClass.java) and [`ConstantsAndVariables`](https://github.com/stanfordnlp/CoreNLP/blob/v4.5.9/src/edu/stanford/nlp/patterns/ConstantsAndVariables.java).

### Input

The input consists of a file or directory of text and files with seed sets of entities for each label. In the example, we try to learn names of U.S. presidents and vice-presidents, names of their family members, and places they are related to from text copied from the White House website.

### Running

To run with your properties file, in the folder of the CoreNLP version you downloaded:

```bash
java -cp "*" edu.stanford.nlp.patterns.GetPatternsFromDataMultiClass -props example.properties
```

### Output

The output files are the following, where `$v` means the value of the variable `v` in the properties file. They are in `$outDir/$identifier/`, in a folder for each label:

| File | Contents |
| --- | --- |
| learnedwords.txt | learned words, iterations are separated by newlines |
| learnedpatterns.txt | learned patterns, iterations are separated by newlines |
| patterns.json | output json file for visualization |
| words.json | output json file for visualization |
| tokensmatchedpatterns.json | output json file for visualization |

### Questions

There are answers to commonly asked questions in [the SPIED FAQ](https://docs.google.com/document/d/19m_venIHdA_qfICEQaRbLuyX-JEysm5eTMyIKPTrXmE/edit?usp=sharing).

## Visualization

The visualization is meant to aid developers of information extraction systems in creating better systems efficiently and effectively. It has an entity centric view and a pattern centric view. An earlier version of the visual interface is described in:

> Sonal Gupta and Christopher D. Manning. 2014. [SPIED: Stanford Pattern-based Information Extraction and Diagnostics](https://aclanthology.org/W14-3106/). In *Proceedings of the ACL 2014 Workshop on Interactive Language Learning, Visualization, and Interfaces (ACL-ILLVI)*.

This is the entity centric view, comparing two systems:

[![Entity centric view, with a list of the entities learned at each iteration](assets/images/patternviz-entity-centric.png)](assets/images/patternviz-entity-centric.png)

This is the pattern centric view:

[![Pattern centric view, with a list of the patterns learned at each iteration](assets/images/patternviz-pattern-centric.png)](assets/images/patternviz-pattern-centric.png)

The code for the visualization, SPIED-viz, is [on GitHub](https://github.com/sonalgupta/SPIED-viz). See its [README](https://github.com/sonalgupta/SPIED-viz/blob/master/README.md) for how to set it up. It also has scripts which download Stanford CoreNLP 3.4.1 and set up the files for running a demo: [setupWithCoreNLP.sh](https://github.com/sonalgupta/SPIED-viz/blob/master/setupWithCoreNLP.sh) and [demo.sh](https://github.com/sonalgupta/SPIED-viz/blob/master/demo.sh).

SPIED-viz is licensed under the full GPL, which allows its use for research purposes, free software projects, software services, etc., but not in distributed [proprietary software](http://www.gnu.org/licenses/gpl-faq.html#GPLInProprietarySystem).

SPIED was first released on July 1, 2014.
