---
layout: page
title: Contributing
keywords: contributing, contributions, CLA, contributor license agreement, pull request
permalink: '/contributing.html'
nav_order: 9
toc: false
parent: Resources
---

We're really happy to get bug fixes and contributions to Stanford CoreNLP. Please send them as pull requests [on our GitHub](https://github.com/stanfordnlp/CoreNLP).

## Licensing your contribution

Stanford CoreNLP is copyright by Stanford. (Technically, by The Board of Trustees of The Leland Stanford Junior University.) As well as the open source GPL version of Stanford CoreNLP, it is available for licensing from Stanford.

In order for us to continue to be able to dual-license Stanford CoreNLP, we need to make sure that contributions from others do not restrict Stanford from separately licensing the code.

Therefore, we can accept contributions on any of the following terms:

* If your contribution is a bug fix of 6 lines or less of new code, we will accept it on the basis that both you and us regard the contribution as de minimis, and not requiring further hassle.
* You can declare that the contribution is in the public domain (in your commit message or pull request).
* You can make your contribution available under a non-restrictive open source license, such as the Revised (or 3-clause) BSD license, with appropriate licensing information included with the submitted code.
* You can sign and return to us a contributor license agreement (CLA), explicitly licensing us to be able to use the code.

There are two versions of the contributor license agreement:

* [Contributor License Agreement for Individuals](files/CLA/individual.html)
* [Contributor License Agreement for Corporations](files/CLA/corporate.html)

You can send a signed agreement to us, or ask us questions about licensing, at `java-nlp-support@lists.stanford.edu`.

## Development

You should do development against [our dev branch](https://github.com/stanfordnlp/CoreNLP/tree/dev). The project's source code is in UTF-8 character encoding.

You should make sure that all unit tests still pass. (In general, you will not be able to run our integration tests, since they rely on resources in our filesystem.) There are [instructions for building the code](https://github.com/stanfordnlp/CoreNLP#build-instructions) in the README.
