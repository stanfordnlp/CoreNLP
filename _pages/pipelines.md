---
layout: page
title: How Pipelines Work
keywords: pipeline, annotator
permalink: '/pipelines.html'
nav_order: 3
toc: false
parent: Pipeline
---

## Annotations and Annotators

CoreNLP implements an annotation pipeline. An `Annotation` object is used that stores analyses of a piece of text. It is a `Map`. Initially, the text of a document is added to the `Annotation` as its only contents. Then, an `AnnotationPipeline` is run on the `Annotation`. An `AnnotationPipeline` is essentially a `List` of `Annotator`s, each of which is run in turn. (And an `AnnotationPipeline` is itself an Annotator, so you can actually nest `AnnotationPipeline`s inside each other.) Each `Annotator` reads the value of one or more keys from the `Annotation`, does some natural language analysis, and then writes the results back to the `Annotation`. Typically, each `Annotator` stores its analyses under different keys, so that the information stored in an `Annotation` is cumulative rather than things being overwritten. The overall process is shown in this picture.

![AnnotationPipeline picture](assets/images/AnnotationPipeline.png)

For the more technically inclined, an `Annotation` is stored as a typesafe heterogeneous map, following the ideas for this data
type presented by Bloch (2008) “Effective Java”.

Around this basic skeleton, `StanfordCoreNLP` adds a lot of stuff, for processing options, caching `Annotator`s, writing output in different formats, and all the other modcons of life. Normally, this stuff is convenient to have. However, if it is getting in your way, you can actually fairly easily make your own `AnnotationPipeline` using either or both of the various `Annotator`s provided with CoreNLP or additional implementations of `Annotator` that you write. In Java code, creating an `AnnotationPipeline` looks something like this:

```java
  public AnnotationPipeline buildPipeline(Properties props) {
    AnnotationPipeline pl = new AnnotationPipeline();
    // this also splits the text into sentences
    pl.addAnnotator(new TokenizerAnnotator(false));
    pl.addAnnotator(new POSTaggerAnnotator(false));
    pl.addAnnotator(new MorphaAnnotator(false));
    pl.addAnnotator(new TimeAnnotator("sutime", props));
    return pl;
  }
  ```

This pipeline could be used like this:

```java
AnnotationPipeline pipeline = buildPipeline(new Properties());
Annotation annotation = new Annotation("It's like a topography that is made from cartography of me.");
pipeline.annotate(annotation);
```

An Annotator
is a class that implements three methods: a single
method for analysis, and two that describe the
dependencies between analysis steps:

```java
public void annotate(Annotation annotation);
public Set<Class<? extends CoreAnnotation>> requirementsSatisfied();
public Set<Class<? extends CoreAnnotation>> requires();
```

With a custom analysis pipeline, only the first method is used. The other two methods are used in `StanfordCoreNLP` to check for dependencies between `Annotator`s.

A new thing provided with v.3.9 of CoreNLP is a default `WebServiceAnnotator`. This is an abstract implementation of an `Annotator` that makes it relatively easy to tie external webservices into a CoreNLP `AnnotationPipeline`. You simply have to provide a class that extends this class and which specifies three methods which say how to call your webservice, how to check if it’s running, and (optionally) how to start the webservice.
