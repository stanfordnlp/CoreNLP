// EnglishGrammaticalStructureTest -- unit tests for Stanford dependencies.
// Copyright © 2005, 2011, 2013, 2019 The Board of Trustees of
// The Leland Stanford Junior University. All Rights Reserved.
//
// This program is free software; you can redistribute it and/or
// modify it under the terms of the GNU General Public License
// as published by the Free Software Foundation; either version 2
// of the License, or (at your option) any later version.
//
// This program is distributed in the hope that it will be useful,
// but WITHOUT ANY WARRANTY; without even the implied warranty of
// MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
// GNU General Public License for more details.
//
// You should have received a copy of the GNU General Public License
// along with this program.  If not, see http://www.gnu.org/licenses/ .
//
// For more information, bug reports, fixes, contact:
//    Christopher Manning
//    Dept of Computer Science, Gates 2A
//    Stanford CA 94305-9020
//    USA
//    Support/Questions: parser-user@lists.stanford.edu
//    Licensing: parser-support@lists.stanford.edu

package edu.stanford.nlp.trees;

import java.util.Arrays;
import java.util.Collection;

import org.junit.Assert;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;
import org.junit.runners.Parameterized.Parameters;

import edu.stanford.nlp.trees.GrammaticalStructure.Extras;


/** Test cases for Universal Dependencies English typed dependencies (Stanford dependencies).
 *
 *  @author Marie-Catherine de Marneffe (mcdm)
 *  @author Christopher Manning
 *  @author John Bauer
 *  @author Sebastian Schuster
 */

@RunWith(Parameterized.class)
public class UniversalEnglishGrammaticalStructureTest extends Assert {


  private String testTree;
  private String testAnswer;
  private TestType type;


  private enum TestType {
    BASIC, //Basic conversion, no extra dependencies or collapsing
    COPULA_HEAD, //Basic conversion with copula being the head
    NON_COLLAPSED, //Basic conversion + extra dependencies
    NON_COLLAPSED_SEPARATOR, //Basic conversion + extra dependencies appended at the end
    COLLAPSED, //Collapsed relations
    CC_PROCESSED, //CCprocessed relations
  }


  /**
   *
   * Contains a list of type-constituency tree-dependency relations triplets.
   * Depending on the test t
   */
  @Parameters
  public static Collection<Object[]> testCases() {
    return Arrays.asList(new Object[][] {
        /* basic relations */
        {TestType.BASIC,
          "(ROOT (S (NP (NNP Reagan)) (VP (VBZ has) (VP (VBN died))) (. .)))",
          "nsubj(died-3, Reagan-1)\n" +
           "aux(died-3, has-2)\n" +
           "root(ROOT-0, died-3)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (NNP Kennedy)) (VP (VBZ has) (VP (VBN been) (VP (VBN killed)))) (. .)))",
          "nsubj:pass(killed-4, Kennedy-1)\n" +
           "aux(killed-4, has-2)\n" +
           "aux:pass(killed-4, been-3)\n" +
           "root(ROOT-0, killed-4)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (NNP Bill)) (VP (VBZ is) (NP (DT an) (JJ honest) (NN man))) (. .)))",
          "nsubj(man-5, Bill-1)\n" +
           "cop(man-5, is-2)\n" +
           "det(man-5, an-3)\n" +
           "amod(man-5, honest-4)\n" +
           "root(ROOT-0, man-5)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (NNP Bill)) (VP (VBZ is) (ADJP (JJ big) (CC and) (JJ honest))) (. .)))",
          "nsubj(big-3, Bill-1)\n" +
           "cop(big-3, is-2)\n" +
           "root(ROOT-0, big-3)\n" +
           "cc(honest-5, and-4)\n" +
           "conj(big-3, honest-5)\n"},
         // What does Mary seem to have?
         // correctWHAttachment moves the fronted WH word off the control
         // verb and onto the verb of the embedded clause: it is the object
         // of "have", not of "seem".  XCOMP_PATTERN is what finds these.
         {TestType.BASIC,
          "(ROOT (SBARQ (WHNP (WP What)) (SQ (VBZ does) (NP (NNP Mary)) (VP (VB seem) (S (VP (TO to) (VP (VB have)))))) (. ?)))",
          "obj(have-6, What-1)\n" +
           "aux(seem-4, does-2)\n" +
           "nsubj(seem-4, Mary-3)\n" +
           "root(ROOT-0, seem-4)\n" +
           "mark(have-6, to-5)\n" +
           "xcomp(seem-4, have-6)\n"},

         // What does Mary like to eat?
         // The same reattachment for a control verb which cannot take the
         // WH word as its own object.
         {TestType.BASIC,
          "(ROOT (SBARQ (WHNP (WP What)) (SQ (VBZ does) (NP (NNP Mary)) (VP (VB like) (S (VP (TO to) (VP (VB eat)))))) (. ?)))",
          "obj(eat-6, What-1)\n" +
           "aux(like-4, does-2)\n" +
           "nsubj(like-4, Mary-3)\n" +
           "root(ROOT-0, like-4)\n" +
           "mark(eat-6, to-5)\n" +
           "xcomp(like-4, eat-6)\n"},

         // What did Mary want to eat?
         // "want" can take an object of its own and has none here, so the
         // reattachment is declined and the WH word stays put.  This is the
         // case which fails if the pattern is broadened too far.
         {TestType.BASIC,
          "(ROOT (SBARQ (WHNP (WP What)) (SQ (VBD did) (NP (NNP Mary)) (VP (VB want) (S (VP (TO to) (VP (VB eat)))))) (. ?)))",
          "dep(want-4, What-1)\n" +
           "aux(want-4, did-2)\n" +
           "nsubj(want-4, Mary-3)\n" +
           "root(ROOT-0, want-4)\n" +
           "mark(eat-6, to-5)\n" +
           "xcomp(want-4, eat-6)\n"},

         // What did Mary tell John to bring?
         // "John" is also a candidate for the wh node, so this only comes
         // out right because XCOMP_PATTERN constrains the wh word by tag
         // rather than leaving it to the java.
         {TestType.BASIC,
          "(ROOT (SBARQ (WHNP (WP What)) (SQ (VBD did) (NP (NNP Mary)) (VP (VB tell) (NP (NNP John)) (S (VP (TO to) (VP (VB bring)))))) (. ?)))",
          "obj(bring-7, What-1)\n" +
           "aux(tell-4, did-2)\n" +
           "nsubj(tell-4, Mary-3)\n" +
           "root(ROOT-0, tell-4)\n" +
           "obj(tell-4, John-5)\n" +
           "mark(bring-7, to-6)\n" +
           "xcomp(tell-4, bring-7)\n"},

         {TestType.BASIC,
          "(ROOT (S (NP (NNP Clinton)) (VP (VBD defeated) (NP (NNP Dole))) (. .)))",
          "nsubj(defeated-2, Clinton-1)\n" +
           "root(ROOT-0, defeated-2)\n" +
           "obj(defeated-2, Dole-3)\n"},
         {TestType.BASIC,
          "(ROOT (S (SBAR (WHNP (WP What)) (S (NP (PRP she)) (VP (VBD said)))) (VP (VBZ is) (ADJP (JJ untrue))) (. .)))",
          "obj(said-3, What-1)\n" +
           "nsubj(said-3, she-2)\n" +
           "csubj(untrue-5, said-3)\n" +
           "cop(untrue-5, is-4)\n" +
           "root(ROOT-0, untrue-5)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (NNP Dole)) (VP (VBD was) (VP (VBN defeated) (PP (IN by) (NP (NNP Clinton))))) (. .)))",
          "nsubj:pass(defeated-3, Dole-1)\n" +
           "aux:pass(defeated-3, was-2)\n" +
           "root(ROOT-0, defeated-3)\n" +
           "case(Clinton-5, by-4)\n" +
           "obl(defeated-3, Clinton-5)\n"},
         {TestType.BASIC,
          "(ROOT (S (SBAR (IN That) (S (NP (PRP she)) (VP (VBD lied)))) (VP (VBD was) (VP (VBN suspected) (PP (IN by) (NP (NN everyone))))) (. .)))",
          "mark(lied-3, That-1)\n" +
           "nsubj(lied-3, she-2)\n" +
           "csubj:pass(suspected-5, lied-3)\n" +
           "aux:pass(suspected-5, was-4)\n" +
           "root(ROOT-0, suspected-5)\n" +
           "case(everyone-7, by-6)\n" +
           "obl(suspected-5, everyone-7)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (PRP She)) (VP (VBD gave) (NP (PRP me)) (NP (DT a) (NN raise))) (. .)))",
          "nsubj(gave-2, She-1)\n" +
           "root(ROOT-0, gave-2)\n" +
           "iobj(gave-2, me-3)\n" +
           "det(raise-5, a-4)\n" +
           "obj(gave-2, raise-5)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (PRP I)) (VP (VBP like) (S (VP (TO to) (VP (VB swim))))) (. .)))",
          "nsubj(like-2, I-1)\n" +
           "root(ROOT-0, like-2)\n" +
           "mark(swim-4, to-3)\n" +
           "xcomp(like-2, swim-4)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (PRP I)) (VP (VBD sat) (PP (IN on) (NP (DT the) (NN chair)))) (. .)))",
          "nsubj(sat-2, I-1)\n" +
           "root(ROOT-0, sat-2)\n" +
           "case(chair-5, on-3)\n" +
           "det(chair-5, the-4)\n" +
           "obl(sat-2, chair-5)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (PRP We)) (VP (VBP have) (NP (NP (DT no) (JJ useful) (NN information)) (PP (IN on) (SBAR (IN whether) (S (NP (NNS users)) (VP (VBP are) (PP (IN at) (NP (NN risk))))))))) (. .)))",
          "nsubj(have-2, We-1)\n" +
           "root(ROOT-0, have-2)\n" +
           "det(information-5, no-3)\n" +
           "amod(information-5, useful-4)\n" +
           "obj(have-2, information-5)\n" +
           "mark(risk-11, on-6)\n" +
           "mark(risk-11, whether-7)\n" +
           "nsubj(risk-11, users-8)\n" +
           "cop(risk-11, are-9)\n" +
           "case(risk-11, at-10)\n" +
           "acl(information-5, risk-11)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (PRP They)) (VP (VBD heard) (PP (IN about) (NP (NN asbestos))) (S (VP (VBG having) (NP (JJ questionable) (NNS properties))))) (. .)))",
          "nsubj(heard-2, They-1)\n" +
           "root(ROOT-0, heard-2)\n" +
           "case(asbestos-4, about-3)\n" +
           "obl(heard-2, asbestos-4)\n" +
           "xcomp(heard-2, having-5)\n" +
           "amod(properties-7, questionable-6)\n" +
           "obj(having-5, properties-7)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (PRP He)) (VP (VBZ says) (SBAR (IN that) (S (NP (PRP you)) (VP (VBP like) (S (VP (TO to) (VP (VB swim)))))))) (. .)))",
          "nsubj(says-2, He-1)\n" +
           "root(ROOT-0, says-2)\n" +
           "mark(like-5, that-3)\n" +
           "nsubj(like-5, you-4)\n" +
           "ccomp(says-2, like-5)\n" +
           "mark(swim-7, to-6)\n" +
           "xcomp(like-5, swim-7)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (PRP I)) (VP (VBP am) (ADJP (JJ certain) (SBAR (IN that) (S (NP (PRP he)) (VP (VBD did) (NP (PRP it))))))) (. .)))",
          "nsubj(certain-3, I-1)\n" +
           "cop(certain-3, am-2)\n" +
           "root(ROOT-0, certain-3)\n" +
           "mark(did-6, that-4)\n" +
           "nsubj(did-6, he-5)\n" +
           "ccomp(certain-3, did-6)\n" +
           "obj(did-6, it-7)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (PRP I)) (VP (VBP admire) (NP (DT the) (NN fact) (SBAR (IN that) (S (NP (PRP you)) (VP (VBP are) (ADJP (JJ honest))))))) (. .)))",
          "nsubj(admire-2, I-1)\n" +
           "root(ROOT-0, admire-2)\n" +
           "det(fact-4, the-3)\n" +
           "obj(admire-2, fact-4)\n" +
           "mark(honest-8, that-5)\n" +
           "nsubj(honest-8, you-6)\n" +
           "cop(honest-8, are-7)\n" +
           "acl(fact-4, honest-8)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (EX There)) (VP (VBZ is) (NP (NP (DT a) (NN chance)) (SBAR (IN that) (S (NP (PRP he)) (VP (VBD left)))))) (. .)))",
          "expl(is-2, There-1)\n" +
           "root(ROOT-0, is-2)\n" +
           "det(chance-4, a-3)\n" +
           "nsubj(is-2, chance-4)\n" +
           "mark(left-7, that-5)\n" +
           "nsubj(left-7, he-6)\n" +
           "acl(chance-4, left-7)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (NNS Yields)) (VP (VBP assume) (NP (NP (NN reinvestment)) (CC and) (SBAR (IN that) (S (NP (NNS yields)) (VP (VBP continue)))))) (. .)))",
          "nsubj(assume-2, Yields-1)\n" +
           "root(ROOT-0, assume-2)\n" +
           "obj(assume-2, reinvestment-3)\n" +
           "cc(continue-7, and-4)\n" +
           "mark(continue-7, that-5)\n" +
           "nsubj(continue-7, yields-6)\n" +
           "conj(reinvestment-3, continue-7)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (DT This) (NN tin) (NN can)) (VP (VBZ contains) (NNS beets)) (. .)))",
          "det(can-3, This-1)\n" +
           "compound(can-3, tin-2)\n" +
           "nsubj(contains-4, can-3)\n" +
           "root(ROOT-0, contains-4)\n" +
           "obj(contains-4, beets-5)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (PRP He)) (VP (VBD put) (NN salt) (PP (IN in) (NN soup))) (. .)))",
          "nsubj(put-2, He-1)\n" +
           "root(ROOT-0, put-2)\n" +
           "obj(put-2, salt-3)\n" +
           "case(soup-5, in-4)\n" +
           "obl(put-2, soup-5)\n"},
         {TestType.BASIC,
          "(ROOT (S (NN Salt) (VP (VBZ helps)) (. .)))",
          "nsubj(helps-2, Salt-1)\n" +
           "root(ROOT-0, helps-2)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (PRP He)) (VP (VBD bought) (NN salt) (CC and) (NN pepper)) (. .)))",
          "nsubj(bought-2, He-1)\n" +
           "root(ROOT-0, bought-2)\n" +
           "obj(bought-2, salt-3)\n" +
           "cc(pepper-5, and-4)\n" +
           "conj(salt-3, pepper-5)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (PRP They)) (VP (NN yield) (NP (JJR more) (NN output))) (. .)))",
          "nsubj(yield-2, They-1)\n" +
           "root(ROOT-0, yield-2)\n" +
           "amod(output-4, more-3)\n" +
           "obj(yield-2, output-4)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (PRP You)) (VP (MD shall) (RB not) (VB pass)) (. .)))",
          "nsubj(pass-4, You-1)\n" +
           "aux(pass-4, shall-2)\n" +
           "advmod(pass-4, not-3)\n" +
           "root(ROOT-0, pass-4)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (PRP He)) (VP (MD will) (VB eat) (NN cake)) (. .)))",
          "nsubj(eat-3, He-1)\n" +
           "aux(eat-3, will-2)\n" +
           "root(ROOT-0, eat-3)\n" +
           "obj(eat-3, cake-4)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (DT A) (NN shortage)) (VP (VBZ leaves) (S (NP (NNS patients)) (VP (VBG facing) (NP (DT a) (NN wait))))) (. .)))",
          "det(shortage-2, A-1)\n" +
           "nsubj(leaves-3, shortage-2)\n" +
           "root(ROOT-0, leaves-3)\n" +
           "obj(leaves-3, patients-4)\n" +
           "xcomp(leaves-3, facing-5)\n" +
           "det(wait-7, a-6)\n" +
           "obj(facing-5, wait-7)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (PRP They)) (VP (VBP see) (S (NP (NN resistance)) (ADVP (RB finally)) (VP (VBG crumbling)))) (. .)))",
          "nsubj(see-2, They-1)\n" +
           "root(ROOT-0, see-2)\n" +
           "obj(see-2, resistance-3)\n" +
           "advmod(crumbling-5, finally-4)\n" +
           "xcomp(see-2, crumbling-5)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (PRP It)) (VP (VBD necessitated) (S (NP (PRP$ our)) (VP (VBG filing) (NP (NN Chapter) (CD 11))))) (. .)))",
          "nsubj(necessitated-2, It-1)\n" +
           "root(ROOT-0, necessitated-2)\n" +
           "nsubj(filing-4, our-3)\n" +
           "ccomp(necessitated-2, filing-4)\n" +
           "obj(filing-4, Chapter-5)\n" +
           "nummod(Chapter-5, 11-6)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (DT Some) (NNS commentators)) (VP (VBP have) (VP (VBN opposed) (S (NP (NNP Canada) (POS 's)) (VP (VBG joining) (NP (DT the) (NN group)))))) (. .)))",
           "det(commentators-2, Some-1)\n" +
           "nsubj(opposed-4, commentators-2)\n" +
           "aux(opposed-4, have-3)\n" +
           "root(ROOT-0, opposed-4)\n" +
           "nsubj(joining-7, Canada-5)\n" +
           "case(Canada-5, 's-6)\n" +
           "ccomp(opposed-4, joining-7)\n" +
           "det(group-9, the-8)\n" +
           "obj(joining-7, group-9)\n"},
         // 's here is a mistagged "us", not a possessive
         {TestType.BASIC,
          "(ROOT (S (VP (VB Let) (S (NP (POS 's)) (VP (VB close) (NP (DT the) (NN door))))) (. .)))",
           "root(ROOT-0, Let-1)\n" +
           "obj(Let-1, 's-2)\n" +
           "xcomp(Let-1, close-3)\n" +
           "det(door-5, the-4)\n" +
           "obj(close-3, door-5)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (PRP It)) (VP (MD will) (VP (VB be) (S (NP (NNP Janet)) (VP (VBG signing))))) (. .)))",
          "nsubj(Janet-4, It-1)\n" +
           "aux(Janet-4, will-2)\n" +
           "cop(Janet-4, be-3)\n" +
           "root(ROOT-0, Janet-4)\n" +
           "acl(Janet-4, signing-5)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (NN Soup)) (VP (MD can) (VP (VB make) (S (NP (PRP you)) (VP (VB feel) (ADJP (JJR better)))))) (. .)))",
          "nsubj(make-3, Soup-1)\n" +
           "aux(make-3, can-2)\n" +
           "root(ROOT-0, make-3)\n" +
           "obj(make-3, you-4)\n" +
           "xcomp(make-3, feel-5)\n" +
           "xcomp(feel-5, better-6)\n"},
         {TestType.BASIC,
          "(ROOT (SBARQ (WHADJP (WRB How) (JJ old)) (SQ (VBZ is) (NP (PRP$ your) (NN cousin))) (. ?)))",
          "advmod(old-2, How-1)\n" +
           "root(ROOT-0, old-2)\n" +
           "cop(old-2, is-3)\n" +
           "nmod:poss(cousin-5, your-4)\n" +
           "nsubj(old-2, cousin-5)\n"},
         {TestType.BASIC,
          "(ROOT (SBARQ (WHADJP (WRB How) (JJ old)) (SQ (VBZ is) (NP (PRP she)) (VP (VBG turning))) (. ?)))",
          "advmod(old-2, How-1)\n" +
           "xcomp(turning-5, old-2)\n" +
           "aux(turning-5, is-3)\n" +
           "nsubj(turning-5, she-4)\n" +
           "root(ROOT-0, turning-5)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (PRP I)) (VP (VBP wonder) (SBAR (WHADJP (WRB how) (JJ strong)) (S (NP (PRP it)) (VP (MD will) (VP (VB be) (PP (IN at) (NP (DT the) (NN plant)))))))) (. .)))",
          "nsubj(wonder-2, I-1)\n" +
           "root(ROOT-0, wonder-2)\n" +
           "advmod(strong-4, how-3)\n" +
           "ccomp(wonder-2, strong-4)\n" +
           "nsubj(strong-4, it-5)\n" +
           "aux(strong-4, will-6)\n" +
           "cop(strong-4, be-7)\n" +
           "case(plant-10, at-8)\n" +
           "det(plant-10, the-9)\n" +
           "obl(strong-4, plant-10)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (PRP I)) (VP (VBP wonder) (SBAR (WHADJP (WRB how) (JJ big)) (S (NP (PRP it)) (VP (VBZ is))))) (. .)))",
          "nsubj(wonder-2, I-1)\n" +
           "root(ROOT-0, wonder-2)\n" +
           "advmod(big-4, how-3)\n" +
           "ccomp(wonder-2, big-4)\n" +
           "nsubj(big-4, it-5)\n" +
           "cop(big-4, is-6)\n"},
         // coordinated wh-clauses, where the first conjunct is the head
         {TestType.BASIC,
          "(ROOT (S (NP (PRP I)) (VP (VBP wonder) (SBAR (SBAR (WHNP (WP who)) (S (VP (VBD came)))) (CC and) (SBAR (WHNP (WP what)) (S (NP (PRP they)) (VP (VBD brought)))))) (. .)))",
          "nsubj(wonder-2, I-1)\n" +
           "root(ROOT-0, wonder-2)\n" +
           "nsubj(came-4, who-3)\n" +
           "ccomp(wonder-2, came-4)\n" +
           "cc(brought-8, and-5)\n" +
           "obj(brought-8, what-6)\n" +
           "nsubj(brought-8, they-7)\n" +
           "conj(came-4, brought-8)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (PRP I)) (VP (VBD remembered) (SBAR (SBAR (WHADJP (WRB how) (JJ hard)) (S (NP (PRP it)) (VP (VBD was)))) (CC and) (SBAR (WHNP (WDT what) (NNS pitfalls)) (S (VP (VBD awaited) (NP (PRP us))))))) (. .)))",
          "nsubj(remembered-2, I-1)\n" +
           "root(ROOT-0, remembered-2)\n" +
           "advmod(hard-4, how-3)\n" +
           "ccomp(remembered-2, hard-4)\n" +
           "nsubj(hard-4, it-5)\n" +
           "cop(hard-4, was-6)\n" +
           "cc(awaited-10, and-7)\n" +
           "det(pitfalls-9, what-8)\n" +
           "nsubj(awaited-10, pitfalls-9)\n" +
           "conj(hard-4, awaited-10)\n" +
           "obj(awaited-10, us-11)\n"},
         // the clause after the copula does not keep the adjective from moving
         {TestType.BASIC,
          "(ROOT (S (NP (PRP I)) (VP (VBD realized) (SBAR (WHADJP (WRB how) (JJ difficult)) (S (NP (PRP it)) (VP (VBZ is) (SBAR (IN for) (S (NP (DT a) (NN person)) (VP (TO to) (VP (VB live)))))))))) (. .)))",
          "nsubj(realized-2, I-1)\n" +
           "root(ROOT-0, realized-2)\n" +
           "advmod(difficult-4, how-3)\n" +
           "ccomp(realized-2, difficult-4)\n" +
           "expl(difficult-4, it-5)\n" +
           "cop(difficult-4, is-6)\n" +
           "mark(live-11, for-7)\n" +
           "det(person-9, a-8)\n" +
           "nsubj(live-11, person-9)\n" +
           "mark(live-11, to-10)\n" +
           "csubj(difficult-4, live-11)\n"},
         // a clause extraposed from the subject, with "it" as expl
         {TestType.BASIC,
          "(ROOT (S (NP (PRP It)) (VP (VBZ is) (ADJP (JJ hard)) (S (VP (TO to) (VP (VB change) (NP (DT a) (NN habit)))))) (. .)))",
          "expl(hard-3, It-1)\n" +
           "cop(hard-3, is-2)\n" +
           "root(ROOT-0, hard-3)\n" +
           "mark(change-5, to-4)\n" +
           "csubj(hard-3, change-5)\n" +
           "det(habit-7, a-6)\n" +
           "obj(change-5, habit-7)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (PRP It)) (VP (MD would) (VP (VB have) (VP (VBN been) (NP (DT a) (NN shame)) (SBAR (IN that) (S (NP (PRP he)) (VP (VBD left))))))) (. .)))",
          "expl(shame-6, It-1)\n" +
           "aux(shame-6, would-2)\n" +
           "aux(shame-6, have-3)\n" +
           "cop(shame-6, been-4)\n" +
           "det(shame-6, a-5)\n" +
           "root(ROOT-0, shame-6)\n" +
           "mark(left-9, that-7)\n" +
           "nsubj(left-9, he-8)\n" +
           "csubj(shame-6, left-9)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (PRP It)) (VP (VBZ is) (ADJP (JJ unclear)) (SBAR (WHNP (WP what)) (S (NP (PRP he)) (VP (VBZ wants))))) (. .)))",
          "expl(unclear-3, It-1)\n" +
           "cop(unclear-3, is-2)\n" +
           "root(ROOT-0, unclear-3)\n" +
           "obj(wants-6, what-4)\n" +
           "nsubj(wants-6, he-5)\n" +
           "csubj(unclear-3, wants-6)\n"},
         // a why clause after any adjective, but a when clause only after
         // an adjective about knowing
         {TestType.BASIC,
          "(ROOT (S (NP (PRP It)) (VP (VBZ is) (RB n't) (ADJP (JJ clear)) (SBAR (WHADVP (WRB why)) (S (NP (DT that)) (VP (MD should) (VP (VB be) (ADVP (RB so))))))) (. .)))",
          "expl(clear-4, It-1)\n" +
           "cop(clear-4, is-2)\n" +
           "advmod(clear-4, n't-3)\n" +
           "root(ROOT-0, clear-4)\n" +
           "advmod(be-8, why-5)\n" +
           "nsubj(be-8, that-6)\n" +
           "aux(be-8, should-7)\n" +
           "csubj(clear-4, be-8)\n" +
           "advmod(be-8, so-9)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (PRP It)) (VP (VBZ 's) (ADJP (JJ nice)) (SBAR (WHADVP (WRB when)) (S (NP (NNS people)) (VP (VBP say) (ADVP (RB so)))))) (. .)))",
          "nsubj(nice-3, It-1)\n" +
           "cop(nice-3, 's-2)\n" +
           "root(ROOT-0, nice-3)\n" +
           "advmod(say-6, when-4)\n" +
           "nsubj(say-6, people-5)\n" +
           "advcl(nice-3, say-6)\n" +
           "advmod(say-6, so-7)\n"},
         // an infinitive set off by a comma right after the predicate is not extraposed
         {TestType.BASIC,
          "(ROOT (S (NP (PRP It)) (VP (VBZ 's) (ADJP (JJ annoying)) (, ,) (S (VP (TO to) (VP (VB say) (NP (DT the) (JJS least)))))) (. .)))",
          "nsubj(annoying-3, It-1)\n" +
           "cop(annoying-3, 's-2)\n" +
           "root(ROOT-0, annoying-3)\n" +
           "mark(say-6, to-5)\n" +
           "xcomp(annoying-3, say-6)\n" +
           "det(least-8, the-7)\n" +
           "obj(say-6, least-8)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (PRP It)) (VP (VBZ is) (ADJP (JJ difficult)) (, ,) (ADVP (RB however)) (, ,) (S (VP (TO to) (VP (VB justify) (NP (PRP it)))))) (. .)))",
          "expl(difficult-3, It-1)\n" +
           "cop(difficult-3, is-2)\n" +
           "root(ROOT-0, difficult-3)\n" +
           "advmod(difficult-3, however-5)\n" +
           "mark(justify-8, to-7)\n" +
           "csubj(difficult-3, justify-8)\n" +
           "obj(justify-8, it-9)\n"},
         // an infinitive inside the adjective phrase is its complement, and
         // a clause with if is an adverbial clause, so it stays nsubj
         {TestType.BASIC,
          "(ROOT (S (NP (PRP It)) (VP (VBZ is) (ADJP (JJ ready) (S (VP (TO to) (VP (VB spawn)))))) (. .)))",
          "nsubj(ready-3, It-1)\n" +
           "cop(ready-3, is-2)\n" +
           "root(ROOT-0, ready-3)\n" +
           "mark(spawn-5, to-4)\n" +
           "xcomp(ready-3, spawn-5)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (PRP It)) (VP (MD would) (VP (VB be) (ADJP (JJ nice)) (SBAR (IN if) (S (NP (PRP he)) (VP (VBD came)))))) (. .)))",
          "nsubj(nice-4, It-1)\n" +
           "aux(nice-4, would-2)\n" +
           "cop(nice-4, be-3)\n" +
           "root(ROOT-0, nice-4)\n" +
           "mark(came-7, if-5)\n" +
           "nsubj(came-7, he-6)\n" +
           "advcl(nice-4, came-7)\n"},
         {TestType.BASIC,
          "(ROOT (SBARQ (WHADJP (WRB How) (JJ deep)) (SQ (VBZ is) (NP (PRP it)) (VP (VBG going) (S (VP (TO to) (VP (VB be)))))) (. ?)))",
          "advmod(deep-2, How-1)\n" +
           "xcomp(going-5, deep-2)\n" +
           "aux(going-5, is-3)\n" +
           "nsubj(going-5, it-4)\n" +
           "root(ROOT-0, going-5)\n" +
           "mark(deep-2, to-6)\n" +
           "cop(deep-2, be-7)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (PRP I)) (VP (VBP am) (ADJP (JJ ready) (S (VP (TO to) (VP (VB leave)))))) (. .)))",
          "nsubj(ready-3, I-1)\n" +
           "cop(ready-3, am-2)\n" +
           "root(ROOT-0, ready-3)\n" +
           "mark(leave-5, to-4)\n" +
           "xcomp(ready-3, leave-5)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (NNP U.S.) (NNS forces)) (VP (VBP have) (VP (VBN been) (VP (VBN engaged) (PP (IN in) (NP (JJ intense) (NN fighting))) (SBAR (IN after) (S (NP (NNS insurgents)) (VP (VBD launched) (NP (JJ simultaneous) (NNS attacks)))))))) (. .)))",
          "compound(forces-2, U.S.-1)\n" +
           "nsubj:pass(engaged-5, forces-2)\n" +
           "aux(engaged-5, have-3)\n" +
           "aux:pass(engaged-5, been-4)\n" +
           "root(ROOT-0, engaged-5)\n" +
           "case(fighting-8, in-6)\n" +
           "amod(fighting-8, intense-7)\n" +
           "obl(engaged-5, fighting-8)\n" +
           "mark(launched-11, after-9)\n" +
           "nsubj(launched-11, insurgents-10)\n" +
           "advcl(engaged-5, launched-11)\n" +
           "amod(attacks-13, simultaneous-12)\n" +
           "obj(launched-11, attacks-13)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (PRP I)) (VP (VBD saw) (NP (NP (DT the) (NN man)) (SBAR (WHNP (WP who)) (S (NP (PRP you)) (VP (VBP love)))))) (. .)))",
          "nsubj(saw-2, I-1)\n" +
           "root(ROOT-0, saw-2)\n" +
           "det(man-4, the-3)\n" +
           "obj(saw-2, man-4)\n" +
           "obj(love-7, who-5)\n" +
           "nsubj(love-7, you-6)\n" +
           "acl:relcl(man-4, love-7)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (PRP I)) (VP (VBD saw) (NP (NP (DT the) (NN man)) (SBAR (WHNP (WP$ whose) (NP (NN wife))) (S (NP (PRP you)) (VP (VBP love)))))) (. .)))",
          "nsubj(saw-2, I-1)\n" +
           "root(ROOT-0, saw-2)\n" +
           "det(man-4, the-3)\n" +
           "obj(saw-2, man-4)\n" +
           "nmod:poss(wife-6, whose-5)\n" +
           "obj(love-8, wife-6)\n" +
           "nsubj(love-8, you-7)\n" +
           "acl:relcl(man-4, love-8)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (PRP I)) (VP (VBD saw) (NP (NP (DT the) (NN man)) (SBAR (WHNP (WP$ whose) (NN wife)) (S (NP (PRP you)) (VP (VBP love)))))) (. .)))",
          "nsubj(saw-2, I-1)\n" +
           "root(ROOT-0, saw-2)\n" +
           "det(man-4, the-3)\n" +
           "obj(saw-2, man-4)\n" +
           "nmod:poss(wife-6, whose-5)\n" +
           "obj(love-8, wife-6)\n" +
           "nsubj(love-8, you-7)\n" +
           "acl:relcl(man-4, love-8)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (EX There)) (VP (VBZ is) (NP (DT a) (NN statue)) (PP (IN in) (NP (DT the) (NN corner)))) (. .)))",
          "expl(is-2, There-1)\n" +
           "root(ROOT-0, is-2)\n" +
           "det(statue-4, a-3)\n" +
           "nsubj(is-2, statue-4)\n" +
           "case(corner-7, in-5)\n" +
           "det(corner-7, the-6)\n" +
           "obl(is-2, corner-7)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (PRP She)) (VP (VBZ looks) (ADJP (RB very) (JJ beautiful))) (. .)))",
          "nsubj(looks-2, She-1)\n" +
           "root(ROOT-0, looks-2)\n" +
           "advmod(beautiful-4, very-3)\n" +
           "xcomp(looks-2, beautiful-4)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (DT The) (NN accident)) (VP (VBD happened) (SBAR (IN as) (S (NP (DT the) (NN night)) (VP (VBD was) (VP (VBG falling)))))) (. .)))",
          "det(accident-2, The-1)\n" +
           "nsubj(happened-3, accident-2)\n" +
           "root(ROOT-0, happened-3)\n" +
           "mark(falling-8, as-4)\n" +
           "det(night-6, the-5)\n" +
           "nsubj(falling-8, night-6)\n" +
           "aux(falling-8, was-7)\n" +
           "advcl(happened-3, falling-8)\n"},
         {TestType.BASIC,
          "(ROOT (S (SBAR (IN If) (S (NP (PRP you)) (VP (VBP know) (SBAR (WHNP (WP who)) (S (VP (VBD did) (NP (PRP it)))))))) (, ,) (NP (PRP you)) (VP (MD should) (VP (VB tell) (NP (DT the) (NN teacher)))) (. .)))",
          "mark(know-3, If-1)\n" +
           "nsubj(know-3, you-2)\n" +
           "advcl(tell-10, know-3)\n" +
           "nsubj(did-5, who-4)\n" +
           "ccomp(know-3, did-5)\n" +
           "obj(did-5, it-6)\n" +
           "nsubj(tell-10, you-8)\n" +
           "aux(tell-10, should-9)\n" +
           "root(ROOT-0, tell-10)\n" +
           "det(teacher-12, the-11)\n" +
           "obj(tell-10, teacher-12)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP-TMP (JJ Last) (NN night)) (, ,) (NP (PRP I)) (VP (VBP swam) (PP (IN in) (NP (DT the) (NN pool)))) (. .)))",
          "amod(night-2, Last-1)\n" +
           "obl:tmod(swam-5, night-2)\n" +
           "nsubj(swam-5, I-4)\n" +
           "root(ROOT-0, swam-5)\n" +
           "case(pool-8, in-6)\n" +
           "det(pool-8, the-7)\n" +
           "obl(swam-5, pool-8)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (PRP He)) (VP (VBD talked) (PP (TO to) (NP (DT the) (NN president))) (SBAR (IN in) (NN order) (S (VP (TO to) (VP (VB secure) (NP (DT the) (NN account))))))) (. .)))",
          "nsubj(talked-2, He-1)\n" +
           "root(ROOT-0, talked-2)\n" +
           "case(president-5, to-3)\n" +
           "det(president-5, the-4)\n" +
           "obl(talked-2, president-5)\n" +
           "mark(secure-9, in-6)\n" +
           "fixed(in-6, order-7)\n" +
           "mark(secure-9, to-8)\n" +
           "advcl(talked-2, secure-9)\n" +
           "det(account-11, the-10)\n" +
           "obj(secure-9, account-11)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (PRP I)) (VP (VBD saw) (NP (NP (DT the) (NN book)) (SBAR (WHNP (WDT which)) (S (NP (PRP you)) (VP (VBD bought)))))) (. .)))",
          "nsubj(saw-2, I-1)\n" +
           "root(ROOT-0, saw-2)\n" +
           "det(book-4, the-3)\n" +
           "obj(saw-2, book-4)\n" +
           "obj(bought-7, which-5)\n" +
           "nsubj(bought-7, you-6)\n" +
           "acl:relcl(book-4, bought-7)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (NNP Sam)) (VP (VBZ eats) (NP (CD 3) (NN sheep))) (. .)))",
          "nsubj(eats-2, Sam-1)\n" +
           "root(ROOT-0, eats-2)\n" +
           "nummod(sheep-4, 3-3)\n" +
           "obj(eats-2, sheep-4)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (PRP I)) (VP (VBD lost) (NP (QP ($ $) (CD 3.2) (CD billion)))) (. .)))",
          "nsubj(lost-2, I-1)\n" +
           "root(ROOT-0, lost-2)\n" +
           "obj(lost-2, $-3)\n" +
           "compound(billion-5, 3.2-4)\n" +
           "nummod($-3, billion-5)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (QP (RB About) (CD 200)) (NNS people)) (VP (VBD came) (PP (TO to) (NP (DT the) (NN party)))) (. .)))",
          "advmod(200-2, About-1)\n" +
           "nummod(people-3, 200-2)\n" +
           "nsubj(came-4, people-3)\n" +
           "root(ROOT-0, came-4)\n" +
           "case(party-7, to-5)\n" +
           "det(party-7, the-6)\n" +
           "obl(came-4, party-7)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (NP (NNP Sam)) (, ,) (NP (PRP$ my) (NN brother)) (, ,)) (VP (VBZ eats) (NP (JJ red) (NN meat))) (. .)))",
          "nsubj(eats-6, Sam-1)\n" +
           "nmod:poss(brother-4, my-3)\n" +
           "appos(Sam-1, brother-4)\n" +
           "root(ROOT-0, eats-6)\n" +
           "amod(meat-8, red-7)\n" +
           "obj(eats-6, meat-8)\n"},
         {TestType.BASIC,
          "(ROOT (NP (NP (DT The) (JJ Australian) (NNP Broadcasting) (NNP Corporation)) (PRN (-LRB- -LRB-) (NP (NNP ABC)) (-RRB- -RRB-)) (. .)))",
          "det(Corporation-4, The-1)\n" +
           "amod(Corporation-4, Australian-2)\n" +
           "compound(Corporation-4, Broadcasting-3)\n" +
           "root(ROOT-0, Corporation-4)\n" +
           "appos(Corporation-4, ABC-6)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (NNP Bill)) (VP (VBD picked) (NP (NNP Fred)) (PP (IN for) (NP (NP (DT the) (NN team)) (VP (VBG demonstrating) (NP (PRP$ his) (NN incompetence)))))) (. .)))",
          "nsubj(picked-2, Bill-1)\n" +
           "root(ROOT-0, picked-2)\n" +
           "obj(picked-2, Fred-3)\n" +
           "case(team-6, for-4)\n" +
           "det(team-6, the-5)\n" +
           "obl(picked-2, team-6)\n" +
           "acl(team-6, demonstrating-7)\n" +
           "nmod:poss(incompetence-9, his-8)\n" +
           "obj(demonstrating-7, incompetence-9)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (NNP Bill)) (VP (VBZ is) (RB not) (NP (DT a) (NN scientist))) (. .)))",
          "nsubj(scientist-5, Bill-1)\n" +
           "cop(scientist-5, is-2)\n" +
           "advmod(scientist-5, not-3)\n" +
           "det(scientist-5, a-4)\n" +
           "root(ROOT-0, scientist-5)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (NNP Bill)) (VP (VBZ does) (RB n't) (VP (VB drive))) (. .)))",
          "nsubj(drive-4, Bill-1)\n" +
           "aux(drive-4, does-2)\n" +
           "advmod(drive-4, n't-3)\n" +
           "root(ROOT-0, drive-4)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (DT The) (NN director)) (VP (VBZ is) (ADJP (NP (CD 65) (NNS years)) (JJ old))) (. .)))",
          "det(director-2, The-1)\n" +
           "nsubj(old-6, director-2)\n" +
           "cop(old-6, is-3)\n" +
           "nummod(years-5, 65-4)\n" +
           "obl:npmod(old-6, years-5)\n" +
           "root(ROOT-0, old-6)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (DT The) (NN man)) (VP (VBZ is) (ADVP (RB here))) (. .)))",
          "det(man-2, The-1)\n" +
           "nsubj(here-4, man-2)\n" +
           "cop(here-4, is-3)\n" +
           "root(ROOT-0, here-4)\n"},
         // a purpose clause after an adverb predicate is advcl
         {TestType.BASIC,
          "(ROOT (S (NP (PRP I)) (VP (VBP 'm) (ADVP (RB here)) (S (VP (TO to) (VP (VB help))))) (. .)))",
          "nsubj(here-3, I-1)\n" +
           "cop(here-3, 'm-2)\n" +
           "root(ROOT-0, here-3)\n" +
           "mark(help-5, to-4)\n" +
           "advcl(here-3, help-5)\n"},
         // other adverbs after a copula are modifiers
         {TestType.BASIC,
          "(ROOT (S (NP (DT The) (NN goal)) (VP (VBZ is) (ADVP (RB simply)) (S (VP (TO to) (VP (VB win))))) (. .)))",
          "det(goal-2, The-1)\n" +
           "nsubj:outer(win-6, goal-2)\n" +
           "cop(win-6, is-3)\n" +
           "advmod(win-6, simply-4)\n" +
           "mark(win-6, to-5)\n" +
           "root(ROOT-0, win-6)\n"},
         // a clause after a copula with no other predicate is the head,
         // with the subject as nsubj:outer or csubj:outer
         {TestType.BASIC,
          "(ROOT (S (NP (PRP$ Our) (JJ first) (NN goal)) (VP (VBZ is) (S (VP (TO to) (VP (VB provide) (NP (NNS tools)))))) (. .)))",
          "nmod:poss(goal-3, Our-1)\n" +
           "amod(goal-3, first-2)\n" +
           "nsubj:outer(provide-6, goal-3)\n" +
           "cop(provide-6, is-4)\n" +
           "mark(provide-6, to-5)\n" +
           "root(ROOT-0, provide-6)\n" +
           "obj(provide-6, tools-7)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (DT The) (NN problem)) (VP (VBZ is) (SBAR (IN that) (S (NP (NNS customers)) (VP (VBP leave))))) (. .)))",
          "det(problem-2, The-1)\n" +
           "nsubj:outer(leave-6, problem-2)\n" +
           "cop(leave-6, is-3)\n" +
           "mark(leave-6, that-4)\n" +
           "nsubj(leave-6, customers-5)\n" +
           "root(ROOT-0, leave-6)\n"},
         {TestType.BASIC,
          "(ROOT (S (SBAR (WHNP (WP What)) (S (NP (PRP I)) (VP (VBP want)))) (VP (VBZ is) (S (VP (TO to) (VP (VB leave))))) (. .)))",
          "obj(want-3, What-1)\n" +
           "nsubj(want-3, I-2)\n" +
           "csubj:outer(leave-6, want-3)\n" +
           "cop(leave-6, is-4)\n" +
           "mark(leave-6, to-5)\n" +
           "root(ROOT-0, leave-6)\n"},
         // a free relative after a pronoun subject: the wh-word is the
         // head, with the clause as acl:relcl or advcl:relcl
         {TestType.BASIC,
          "(ROOT (S (NP (DT That)) (VP (VBZ 's) (SBAR (WHNP (WP what)) (S (NP (PRP I)) (VP (VBP want))))) (. .)))",
          "nsubj(what-3, That-1)\n" +
           "cop(what-3, 's-2)\n" +
           "root(ROOT-0, what-3)\n" +
           "nsubj(want-5, I-4)\n" +
           "acl:relcl(what-3, want-5)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (DT This)) (VP (VBZ is) (SBAR (WHADVP (WRB where)) (S (NP (DT the) (NN problem)) (VP (VBZ comes) (PRT (RP in)))))) (. .)))",
          "nsubj(where-3, This-1)\n" +
           "cop(where-3, is-2)\n" +
           "root(ROOT-0, where-3)\n" +
           "det(problem-5, the-4)\n" +
           "nsubj(comes-6, problem-5)\n" +
           "advcl:relcl(where-3, comes-6)\n" +
           "compound:prt(comes-6, in-7)\n"},
         // an adverb may come between the copula and the free relative
         {TestType.BASIC,
          "(ROOT (S (NP (DT That)) (VP (VBZ 's) (ADVP (RB just)) (SBAR (WHNP (WP what)) (S (VP (VBD happened))))) (. .)))",
          "nsubj(what-4, That-1)\n" +
           "cop(what-4, 's-2)\n" +
           "advmod(what-4, just-3)\n" +
           "root(ROOT-0, what-4)\n" +
           "acl:relcl(what-4, happened-5)\n"},
         // a fronted wh-adverb is the predicate, so the wh-clause after
         // the copula is an adjunct
         {TestType.BASIC,
          "(ROOT (S (NP (PRP They)) (VP (VBD wondered) (SBAR (WHADVP (WRB where)) (S (NP (PRP it)) (VP (VBD was) (SBAR (WHADVP (WRB when)) (S (NP (PRP they)) (VP (VBD needed) (NP (PRP it)))))))))) (. .)))",
          "nsubj(wondered-2, They-1)\n" +
           "root(ROOT-0, wondered-2)\n" +
           "advmod(was-5, where-3)\n" +
           "nsubj(was-5, it-4)\n" +
           "ccomp(wondered-2, was-5)\n" +
           "advmod(needed-8, when-6)\n" +
           "nsubj(needed-8, they-7)\n" +
           "advcl(was-5, needed-8)\n" +
           "obj(needed-8, it-9)\n"},
         // after an inverted "here", the free relative is the subject
         {TestType.BASIC,
          "(ROOT (SINV (ADVP (RB Here)) (VP (VBZ 's)) (SBAR (WHNP (WP what)) (S (NP (PRP we)) (VP (VBP know)))) (. .)))",
          "root(ROOT-0, Here-1)\n" +
           "cop(Here-1, 's-2)\n" +
           "nsubj(Here-1, what-3)\n" +
           "nsubj(know-5, we-4)\n" +
           "acl:relcl(what-3, know-5)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (RB Here)) (VP (VBZ is) (SBAR (WHADVP (WRB why)) (S (NP (PRP I)) (VP (VBP think) (ADVP (RB so)))))) (. .)))",
          "root(ROOT-0, Here-1)\n" +
           "cop(Here-1, is-2)\n" +
           "nsubj(Here-1, why-3)\n" +
           "nsubj(think-5, I-4)\n" +
           "advcl:relcl(why-3, think-5)\n" +
           "advmod(think-5, so-6)\n"},
         // after a noun subject, a wh-word other than "how" or "why" makes
         // a free relative
         {TestType.BASIC,
          "(ROOT (S (NP (NN Day) (CD six)) (VP (VBD was) (SBAR (WHADVP (WRB when)) (S (NP (PRP I)) (VP (VBD noticed) (NP (PRP it)))))) (. .)))",
          "nsubj(when-4, Day-1)\n" +
           "nummod(Day-1, six-2)\n" +
           "cop(when-4, was-3)\n" +
           "root(ROOT-0, when-4)\n" +
           "nsubj(noticed-6, I-5)\n" +
           "advcl:relcl(when-4, noticed-6)\n" +
           "obj(noticed-6, it-7)\n"},
         // after a noun subject, "how" or "why" makes a clause predicate
         {TestType.BASIC,
          "(ROOT (S (NP (DT The) (NN question)) (VP (VBZ is) (SBAR (WHADVP (WRB how)) (S (NP (PRP they)) (VP (VBD acquired) (NP (PRP it)))))) (. .)))",
          "det(question-2, The-1)\n" +
           "nsubj:outer(acquired-6, question-2)\n" +
           "cop(acquired-6, is-3)\n" +
           "advmod(acquired-6, how-4)\n" +
           "nsubj(acquired-6, they-5)\n" +
           "root(ROOT-0, acquired-6)\n" +
           "obj(acquired-6, it-7)\n"},
         // the outer subject is not passive, even when the clause is
         {TestType.BASIC,
          "(ROOT (S (NP (DT The) (NN point)) (VP (VBZ is) (SBAR (IN that) (S (NP (DT any) (NN piece)) (VP (MD can) (VP (VB be) (VP (VBN used))))))) (. .)))",
          "det(point-2, The-1)\n" +
           "nsubj:outer(used-9, point-2)\n" +
           "cop(used-9, is-3)\n" +
           "mark(used-9, that-4)\n" +
           "det(piece-6, any-5)\n" +
           "nsubj:pass(used-9, piece-6)\n" +
           "aux(used-9, can-7)\n" +
           "aux:pass(used-9, be-8)\n" +
           "root(ROOT-0, used-9)\n"},
         // the modal "be to" with an infinitive of "be" keeps the copula as the head
         {TestType.BASIC,
          "(ROOT (S (CC But) (NP (DT that)) (VP (VBD was) (RB not) (S (VP (TO to) (VP (VB be))))) (. .)))",
          "cc(was-3, But-1)\n" +
           "nsubj(was-3, that-2)\n" +
           "root(ROOT-0, was-3)\n" +
           "advmod(was-3, not-4)\n" +
           "mark(be-6, to-5)\n" +
           "xcomp(was-3, be-6)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (DT The) (NN scheme)) (VP (VBZ is) (S (VP (TO to) (VP (VB be) (VP (VBN administered)))))) (. .)))",
          "det(scheme-2, The-1)\n" +
           "nsubj(is-3, scheme-2)\n" +
           "root(ROOT-0, is-3)\n" +
           "mark(administered-6, to-4)\n" +
           "aux:pass(administered-6, be-5)\n" +
           "xcomp(is-3, administered-6)\n"},
         // a marker before the copula belongs to the clause as a whole
         {TestType.BASIC,
          "(ROOT (S (NP (PRP He)) (VP (VBD left) (SBAR (IN while) (S (NP (PRP he)) (VP (VBD was) (ADJP (JJ sick)))))) (. .)))",
          "nsubj(left-2, He-1)\n" +
           "root(ROOT-0, left-2)\n" +
           "mark(sick-6, while-3)\n" +
           "nsubj(sick-6, he-4)\n" +
           "cop(sick-6, was-5)\n" +
           "advcl(left-2, sick-6)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (PRP He)) (VP (VBZ is) (ADVP (RB still)) (ADVP (RB there))) (. .)))",
          "nsubj(there-4, He-1)\n" +
           "cop(there-4, is-2)\n" +
           "advmod(there-4, still-3)\n" +
           "root(ROOT-0, there-4)\n"},
         // the adverb is the head of its ADVP, with the measure as obl:npmod
         {TestType.BASIC,
          "(ROOT (S (NP (DT The) (NNP Dow)) (VP (VBD was) (ADVP (IN down) (NP (CD 80.53) (NNS points)))) (. .)))",
          "det(Dow-2, The-1)\n" +
           "nsubj(down-4, Dow-2)\n" +
           "cop(down-4, was-3)\n" +
           "root(ROOT-0, down-4)\n" +
           "nummod(points-6, 80.53-5)\n" +
           "obl:npmod(down-4, points-6)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (NNS Earnings)) (VP (VBD were) (ADVP (RB down) (RB slightly))) (. .)))",
          "nsubj(down-3, Earnings-1)\n" +
           "cop(down-3, were-2)\n" +
           "root(ROOT-0, down-3)\n" +
           "advmod(down-3, slightly-4)\n"},
         // far before another adverb is a degree adverb, not the head
         {TestType.BASIC,
          "(ROOT (S (NP (PRP It)) (VP (VBD fell) (ADVP (RB far) (RB short) (PP (IN of) (NP (DT the) (NN goal))))) (. .)))",
          "nsubj(fell-2, It-1)\n" +
           "root(ROOT-0, fell-2)\n" +
           "advmod(short-4, far-3)\n" +
           "advmod(fell-2, short-4)\n" +
           "case(goal-7, of-5)\n" +
           "det(goal-7, the-6)\n" +
           "obl(short-4, goal-7)\n"},
         // the inverted "here's", with the adverb outside the VP or moved into it
         {TestType.BASIC,
          "(ROOT (SINV (ADVP (RB Here)) (VP (VBZ is)) (NP (DT the) (NN link)) (. :)))",
          "root(ROOT-0, Here-1)\n" +
           "cop(Here-1, is-2)\n" +
           "det(link-4, the-3)\n" +
           "nsubj(Here-1, link-4)\n"},
         {TestType.BASIC,
          "(ROOT (SINV (SBAR (IN If) (S (NP (PRP you)) (VP (VBP start)))) (, ,) (ADVP (RB here)) (VP (VBZ 's)) (NP (DT the) (NN sum)) (. .)))",
          "mark(start-3, If-1)\n" +
           "nsubj(start-3, you-2)\n" +
           "advcl(here-5, start-3)\n" +
           "root(ROOT-0, here-5)\n" +
           "cop(here-5, 's-6)\n" +
           "det(sum-8, the-7)\n" +
           "nsubj(here-5, sum-8)\n"},
         {TestType.BASIC,
          "(ROOT (SINV (ADVP (RB There)) (VP (VBZ goes)) (NP (DT the) (NN bus)) (. .)))",
          "advmod(goes-2, There-1)\n" +
           "root(ROOT-0, goes-2)\n" +
           "det(bus-4, the-3)\n" +
           "nsubj(goes-2, bus-4)\n"},
         // a copula with a VP after it is an auxiliary, even after an adverb of place
         {TestType.BASIC,
          "(ROOT (S (NP (PRP It)) (VP (VBZ is) (ADVP (RBR further)) (VP (VBG investigating) (NP (DT the) (NNS causes)))) (. .)))",
          "nsubj(investigating-4, It-1)\n" +
           "aux(investigating-4, is-2)\n" +
           "advmod(investigating-4, further-3)\n" +
           "root(ROOT-0, investigating-4)\n" +
           "det(causes-6, the-5)\n" +
           "obj(investigating-4, causes-6)\n"},
         // a PP after the subject is the predicate of a yes/no question
         {TestType.BASIC,
          "(ROOT (SQ (VBD Was) (NP (NNP bin) (NNP Laden)) (PP (IN behind) (NP (DT the) (NNS attacks))) (. ?)))",
          "cop(attacks-6, Was-1)\n" +
           "compound(Laden-3, bin-2)\n" +
           "nsubj(attacks-6, Laden-3)\n" +
           "case(attacks-6, behind-4)\n" +
           "det(attacks-6, the-5)\n" +
           "root(ROOT-0, attacks-6)\n"},
         // why, how and when are adjuncts, so the question keeps its own predicate
         {TestType.BASIC,
          "(ROOT (SBARQ (WHADVP (WRB Why)) (SQ (VBZ is) (NP (PRP he)) (ADVP (RB here))) (. ?)))",
          "advmod(here-4, Why-1)\n" +
           "cop(here-4, is-2)\n" +
           "nsubj(here-4, he-3)\n" +
           "root(ROOT-0, here-4)\n"},
         {TestType.BASIC,
          "(ROOT (SBARQ (WHADVP (WRB When)) (SQ (VBZ is) (NP (PRP he)) (PP (IN in) (NP (NN town)))) (. ?)))",
          "advmod(town-5, When-1)\n" +
           "cop(town-5, is-2)\n" +
           "nsubj(town-5, he-3)\n" +
           "case(town-5, in-4)\n" +
           "root(ROOT-0, town-5)\n"},
         // an existential question keeps the copula as the head
         {TestType.BASIC,
          "(ROOT (SQ (VBZ Is) (NP (EX there)) (NP (DT a) (NN book)) (PP (IN on) (NP (DT the) (NN table))) (. ?)))",
          "root(ROOT-0, Is-1)\n" +
           "expl(Is-1, there-2)\n" +
           "det(book-4, a-3)\n" +
           "nsubj(Is-1, book-4)\n" +
           "case(table-7, on-5)\n" +
           "det(table-7, the-6)\n" +
           "obl(Is-1, table-7)\n"},
         // the subject of a verbless headline is nsubj of its predicate
         {TestType.BASIC,
          "(ROOT (S (NP (NNP India)) (ADJP (JJ unhappy) (PP (IN with) (NP (NNP Lanka))) (PP (IN over) (NP (NN fighting)))) (. .)))",
          "nsubj(unhappy-2, India-1)\n" +
           "root(ROOT-0, unhappy-2)\n" +
           "case(Lanka-4, with-3)\n" +
           "obl(unhappy-2, Lanka-4)\n" +
           "case(fighting-6, over-5)\n" +
           "obl(unhappy-2, fighting-6)\n"},
         // a PP or ADVP after the subject is the predicate
         {TestType.BASIC,
          "(ROOT (S (NP (NNS Stocks)) (PP (IN on) (NP (DT the) (NN rise))) (NP-TMP (NN today))))",
          "nsubj(rise-4, Stocks-1)\n" +
           "case(rise-4, on-2)\n" +
           "det(rise-4, the-3)\n" +
           "root(ROOT-0, rise-4)\n" +
           "obl:tmod(rise-4, today-5)\n"},
         // a noun head which is not a predicate takes nmod:npmod or nmod:tmod
         {TestType.BASIC,
          "(ROOT (S (NP (DT This) (NN movie)) (VP (VBZ is) (NP (NP (DT a) (NN masterpiece)) (PP (NP-ADV (CD four) (NNS years)) (IN in) (NP (DT the) (NN making))))) (. .)))",
          "det(movie-2, This-1)\n" +
           "nsubj(masterpiece-5, movie-2)\n" +
           "cop(masterpiece-5, is-3)\n" +
           "det(masterpiece-5, a-4)\n" +
           "root(ROOT-0, masterpiece-5)\n" +
           "nummod(years-7, four-6)\n" +
           "nmod:npmod(making-10, years-7)\n" +
           "case(making-10, in-8)\n" +
           "det(making-10, the-9)\n" +
           "nmod(masterpiece-5, making-10)\n"},
         // a tmod with a possessive marker is nmod:poss
         {TestType.BASIC,
          "(ROOT (S (NP (PRP It)) (VP (VBD was) (PP (IN in) (NP (NP-TMP (NN yesterday) (POS 's)) (NN edition)))) (. .)))",
          "nsubj(edition-6, It-1)\n" +
           "cop(edition-6, was-2)\n" +
           "case(edition-6, in-3)\n" +
           "nmod:poss(edition-6, yesterday-4)\n" +
           "case(yesterday-4, 's-5)\n" +
           "root(ROOT-0, edition-6)\n"},
         // an npmod with a case marker of its own is a plain nmod
         {TestType.BASIC,
          "(ROOT (S (NP (PRP They)) (VP (VBD bought) (NP (QP (IN at) (JJS least) (CD three)) (NNS cars))) (. .)))",
          "nsubj(bought-2, They-1)\n" +
           "root(ROOT-0, bought-2)\n" +
           "case(least-4, at-3)\n" +
           "nmod(three-5, least-4)\n" +
           "nummod(cars-6, three-5)\n" +
           "obj(bought-2, cars-6)\n"},
         {TestType.BASIC,
          "(ROOT (S (VP (VB Make) (NP (NP (DT a) (NN meeting)) (PP (IN with) (NP (NNP Bob) (NNP Barnett))) (NP-TMP (NNP Thursday) (PP (IN at) (NP (NN noon))))))))",
          "root(ROOT-0, Make-1)\n" +
           "det(meeting-3, a-2)\n" +
           "obj(Make-1, meeting-3)\n" +
           "case(Barnett-6, with-4)\n" +
           "compound(Barnett-6, Bob-5)\n" +
           "nmod(meeting-3, Barnett-6)\n" +
           "nmod:tmod(meeting-3, Thursday-7)\n" +
           "case(noon-9, at-8)\n" +
           "nmod(Thursday-7, noon-9)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP-SBJ (NN Anytime) (NP-TMP (JJ next) (NN week))) (VP (VBZ works)) (PP (IN for) (NP (NN lunch)))))",
          "nsubj(works-4, Anytime-1)\n" +
           "amod(week-3, next-2)\n" +
           "nmod:tmod(Anytime-1, week-3)\n" +
           "root(ROOT-0, works-4)\n" +
           "case(lunch-6, for-5)\n" +
           "obl(works-4, lunch-6)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (NNS Prices)) (ADVP (RBR higher)) (PP (IN in) (NP (NNP Tokyo)))))",
          "nsubj(higher-2, Prices-1)\n" +
           "root(ROOT-0, higher-2)\n" +
           "case(Tokyo-4, in-3)\n" +
           "obl(higher-2, Tokyo-4)\n"},
         // the same goes for an absolute with "with"
         {TestType.BASIC,
          "(ROOT (S (PP (IN With) (S (NP (NNP Bush)) (PP (IN in) (NP (NN office))))) (, ,) (NP (NNS buyers)) (VP (VBD waited)) (. .)))",
          "mark(office-4, With-1)\n" +
           "nsubj(office-4, Bush-2)\n" +
           "case(office-4, in-3)\n" +
           "advcl(waited-7, office-4)\n" +
           "nsubj(waited-7, buyers-6)\n" +
           "root(ROOT-0, waited-7)\n"},
         // PTB often puts the absolute under an SBAR instead
         {TestType.BASIC,
          "(ROOT (S (SBAR (IN With) (S (NP (NNS pros) (CC and) (NNS cons)) (PP (IN in) (NP (NN limbo))))) (, ,) (NP (PRP I)) (VP (VBP wait)) (. .)))",
          "mark(limbo-6, With-1)\n" +
           "nsubj(limbo-6, pros-2)\n" +
           "cc(cons-4, and-3)\n" +
           "conj(pros-2, cons-4)\n" +
           "case(limbo-6, in-5)\n" +
           "advcl(wait-9, limbo-6)\n" +
           "nsubj(wait-9, I-8)\n" +
           "root(ROOT-0, wait-9)\n"},
         // a verbless absolute set off by commas is advcl
         {TestType.BASIC,
          "(ROOT (S (NP (NNS Consumers)) (, ,) (S (NP (NN credit) (NNS cards)) (PP (IN in) (NP (NN hand)))) (, ,) (VP (VBD waited)) (. .)))",
          "nsubj(waited-8, Consumers-1)\n" +
           "compound(cards-4, credit-3)\n" +
           "nsubj(hand-6, cards-4)\n" +
           "case(hand-6, in-5)\n" +
           "advcl(waited-8, hand-6)\n" +
           "root(ROOT-0, waited-8)\n"},
         // after a comma in the VP, it is an absolute, not a small clause
         {TestType.BASIC,
          "(ROOT (S (NP (PRP He)) (VP (VBD wrote) (NP (DT a) (NN letter)) (, ,) (S (NP (DT this) (NN one)) (PP (IN in) (NP (JJ plain) (NNP English))))) (. .)))",
          "nsubj(wrote-2, He-1)\n" +
           "root(ROOT-0, wrote-2)\n" +
           "det(letter-4, a-3)\n" +
           "obj(wrote-2, letter-4)\n" +
           "det(one-7, this-6)\n" +
           "nsubj(English-10, one-7)\n" +
           "case(English-10, in-8)\n" +
           "amod(English-10, plain-9)\n" +
           "advcl(wrote-2, English-10)\n"},
         // so does a manner adverb in -ly before another predicate
         {TestType.BASIC,
          "(ROOT (S (NP (PRP She)) (VP (VBZ jogs) (, ,) (S (NP (NNS headphones)) (ADVP (RB jauntily)) (PP (IN in) (NP (NN place))))) (. .)))",
          "nsubj(jogs-2, She-1)\n" +
           "root(ROOT-0, jogs-2)\n" +
           "nsubj(place-7, headphones-4)\n" +
           "advmod(place-7, jauntily-5)\n" +
           "case(place-7, in-6)\n" +
           "advcl(jogs-2, place-7)\n"},
         // "never" modifies the predicate rather than being it
         {TestType.BASIC,
          "(ROOT (S (NP (NNS Sales)) (VP (VBD rose)) (, ,) (PP (IN with) (S (NP (DT the) (NN level)) (ADVP (RB never)) (NP (CD 21) (NN %)))) (. .)))",
          "nsubj(rose-2, Sales-1)\n" +
           "root(ROOT-0, rose-2)\n" +
           "mark(%-9, with-4)\n" +
           "det(level-6, the-5)\n" +
           "nsubj(%-9, level-6)\n" +
           "advmod(%-9, never-7)\n" +
           "nummod(%-9, 21-8)\n" +
           "advcl(rose-2, %-9)\n"},
         // "been" is not a passive participle, so "'s" is "has" here
         {TestType.BASIC,
          "(ROOT (S (NP (PRP He)) (VP (VBZ 's) (VP (VBN been) (ADJP (JJ happy)))) (. .)))",
          "nsubj(happy-4, He-1)\n" +
           "aux(happy-4, 's-2)\n" +
           "cop(happy-4, been-3)\n" +
           "root(ROOT-0, happy-4)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (PRP He)) (VP (VBZ 's) (VP (VBN been) (VP (VBN seen)))) (. .)))",
          "nsubj:pass(seen-4, He-1)\n" +
           "aux(seen-4, 's-2)\n" +
           "aux:pass(seen-4, been-3)\n" +
           "root(ROOT-0, seen-4)\n"},
         // "'s got" is "has got", not a passive
         {TestType.BASIC,
          "(ROOT (S (NP (PRP It)) (VP (VBZ 's) (VP (VBN got) (NP (CD four) (NNS wheels)))) (. .)))",
          "nsubj(got-3, It-1)\n" +
           "aux(got-3, 's-2)\n" +
           "root(ROOT-0, got-3)\n" +
           "nummod(wheels-5, four-4)\n" +
           "obj(got-3, wheels-5)\n"},
         // a flat list ending in "etc" has its first item as head, as with a conjunction
         {TestType.BASIC,
          "(ROOT (S (NP (PRP It)) (VP (VBD showed) (NP (NNS clouds) (, ,) (NNS beaches) (, ,) (NNS deserts) (, ,) (FW etc))) (. .)))",
          "nsubj(showed-2, It-1)\n" +
           "root(ROOT-0, showed-2)\n" +
           "obj(showed-2, clouds-3)\n" +
           "conj(clouds-3, beaches-5)\n" +
           "conj(clouds-3, deserts-7)\n" +
           "conj(clouds-3, etc-9)\n"},
         // a flat list whose items have modifiers has the first item as head
         {TestType.BASIC,
          "(ROOT (S (NP (PRP We)) (VP (VBD bought) (NP (JJ red) (NNS apples) (, ,) (JJ green) (NNS pears) (CC and) (JJ ripe) (NNS plums))) (. .)))",
          "nsubj(bought-2, We-1)\n" +
           "root(ROOT-0, bought-2)\n" +
           "amod(apples-4, red-3)\n" +
           "obj(bought-2, apples-4)\n" +
           "amod(pears-7, green-6)\n" +
           "conj(apples-4, pears-7)\n" +
           "cc(plums-10, and-8)\n" +
           "amod(plums-10, ripe-9)\n" +
           "conj(apples-4, plums-10)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (PRP We)) (VP (VBD bought) (NP (JJ red) (NNS apples) (, ,) (JJ green) (NNS pears) (, ,) (FW etc))) (. .)))",
          "nsubj(bought-2, We-1)\n" +
           "root(ROOT-0, bought-2)\n" +
           "amod(apples-4, red-3)\n" +
           "obj(bought-2, apples-4)\n" +
           "amod(pears-7, green-6)\n" +
           "conj(apples-4, pears-7)\n" +
           "conj(apples-4, etc-9)\n"},
         // but a noun shared by the items stays the head
         {TestType.BASIC,
          "(ROOT (S (NP (PRP We)) (VP (VBD watched) (NP (NN steel) (, ,) (NN aluminum) (CC and) (NN copper) (NNS prices))) (. .)))",
          "nsubj(watched-2, We-1)\n" +
           "root(ROOT-0, watched-2)\n" +
           "compound(prices-8, steel-3)\n" +
           "conj(steel-3, aluminum-5)\n" +
           "cc(copper-7, and-6)\n" +
           "conj(steel-3, copper-7)\n" +
           "obj(watched-2, prices-8)\n"},
         // a shared amod copied to a noun conjunct becomes compound
         {TestType.CC_PROCESSED,
          "(ROOT (S (NP (PRP We)) (VP (VBP sell) (NP (ADJP (JJ architectural) (CC and) (NN design)) (NNS services))) (. .)))",
          "nsubj(sell-2, We-1)\n" +
           "root(ROOT-0, sell-2)\n" +
           "amod(services-6, architectural-3)\n" +
           "cc(design-5, and-4)\n" +
           "conj:and(architectural-3, design-5)\n" +
           "compound(services-6, design-5)\n" +
           "obj(sell-2, services-6)\n"},
         // "%" counts as a noun when a shared amod is relabelled
         {TestType.CC_PROCESSED,
          "(ROOT (S (NP (PRP We)) (VP (VBP sell) (NP (ADJP (JJ low) (CC and) (NN %)) (NNS prices))) (. .)))",
          "nsubj(sell-2, We-1)\n" +
           "root(ROOT-0, sell-2)\n" +
           "amod(prices-6, low-3)\n" +
           "cc(%-5, and-4)\n" +
           "conj:and(low-3, %-5)\n" +
           "compound(prices-6, %-5)\n" +
           "obj(sell-2, prices-6)\n"},
         {TestType.CC_PROCESSED,
          "(ROOT (S (NP (PRP It)) (VP (VBZ is) (PP (IN below) (NP (DT the) (NP (NP (CD 85) (NN %)) (CC and) (NP (CD 100) (JJ %))) (NNS reserves)))) (. .)))",
          "nsubj(reserves-10, It-1)\n" +
           "cop(reserves-10, is-2)\n" +
           "case(reserves-10, below-3)\n" +
           "det(reserves-10, the-4)\n" +
           "nummod(%-6, 85-5)\n" +
           "compound(reserves-10, %-6)\n" +
           "cc(%-9, and-7)\n" +
           "nummod(%-9, 100-8)\n" +
           "conj:and(%-6, %-9)\n" +
           "compound(reserves-10, %-9)\n" +
           "root(ROOT-0, reserves-10)\n"},
         // a percentage before a noun: nummod inside, compound outside
         {TestType.BASIC,
          "(ROOT (S (NP (PRP They)) (VP (VBD amassed) (NP (CD 15) (JJ %) (NNS stakes))) (. .)))",
          "nsubj(amassed-2, They-1)\n" +
           "root(ROOT-0, amassed-2)\n" +
           "nummod(%-4, 15-3)\n" +
           "compound(stakes-5, %-4)\n" +
           "obj(amassed-2, stakes-5)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (PRP They)) (VP (VBD amassed) (NP (ADJP (CD 15) (NN %)) (NNS stakes))) (. .)))",
          "nsubj(amassed-2, They-1)\n" +
           "root(ROOT-0, amassed-2)\n" +
           "nummod(%-4, 15-3)\n" +
           "compound(stakes-5, %-4)\n" +
           "obj(amassed-2, stakes-5)\n"},
         // a percentage before a preposition: the object is its nmod
         {TestType.BASIC,
          "(ROOT (S (NP (NNS Prices)) (VP (VBD were) (PP (NP (CD 22) (NN %)) (IN below) (NP (JJ regular) (NNS prices)))) (. .)))",
          "nsubj(%-4, Prices-1)\n" +
           "cop(%-4, were-2)\n" +
           "nummod(%-4, 22-3)\n" +
           "root(ROOT-0, %-4)\n" +
           "case(prices-7, below-5)\n" +
           "amod(prices-7, regular-6)\n" +
           "nmod(%-4, prices-7)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (NNS Shares)) (VP (VBD closed) (PP (NP (CD 3) (NN percent)) (IN above) (NP (DT the) (NN offer) (NN price)))) (. .)))",
          "nsubj(closed-2, Shares-1)\n" +
           "root(ROOT-0, closed-2)\n" +
           "nummod(percent-4, 3-3)\n" +
           "obl(closed-2, percent-4)\n" +
           "case(price-8, above-5)\n" +
           "det(price-8, the-6)\n" +
           "compound(price-8, offer-7)\n" +
           "nmod(percent-4, price-8)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (NNS Profits)) (VP (MD would) (VP (VB be) (PP (NP (NP (CD 40) (NN %)) (CC or) (NP (CD 45) (NN %))) (IN below) (NP (NP (CD 1988) (POS 's)) (NN level))))) (. .)))",
          "nsubj(%-5, Profits-1)\n" +
           "aux(%-5, would-2)\n" +
           "cop(%-5, be-3)\n" +
           "nummod(%-5, 40-4)\n" +
           "root(ROOT-0, %-5)\n" +
           "cc(%-8, or-6)\n" +
           "nummod(%-8, 45-7)\n" +
           "conj(%-5, %-8)\n" +
           "case(level-12, below-9)\n" +
           "nmod:poss(level-12, 1988-10)\n" +
           "case(1988-10, 's-11)\n" +
           "nmod(%-5, level-12)\n"},
         // another measure before a preposition: the object is the head
         // and the measure its npmod
         {TestType.BASIC,
          "(ROOT (S (NP (PRP He)) (VP (VBD left) (PP-TMP (NP (CD two) (NNS days)) (IN after) (NP (DT the) (NN election)))) (. .)))",
          "nsubj(left-2, He-1)\n" +
           "root(ROOT-0, left-2)\n" +
           "nummod(days-4, two-3)\n" +
           "nmod:npmod(election-7, days-4)\n" +
           "case(election-7, after-5)\n" +
           "det(election-7, the-6)\n" +
           "obl(left-2, election-7)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (PRP He)) (VP (VBD left) (SBAR-TMP (NP (CD two) (NNS days)) (IN after) (S (NP (PRP she)) (VP (VBD arrived))))) (. .)))",
          "nsubj(left-2, He-1)\n" +
           "root(ROOT-0, left-2)\n" +
           "nummod(days-4, two-3)\n" +
           "obl:npmod(arrived-7, days-4)\n" +
           "mark(arrived-7, after-5)\n" +
           "nsubj(arrived-7, she-6)\n" +
           "advcl(left-2, arrived-7)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (PRP He)) (VP (VBD died) (PP-TMP (NP (CD two) (NNS days)) (IN after) (S (VP (VBG leaving) (NP (NN office)))))) (. .)))",
          "nsubj(died-2, He-1)\n" +
           "root(ROOT-0, died-2)\n" +
           "nummod(days-4, two-3)\n" +
           "obl:npmod(leaving-6, days-4)\n" +
           "mark(leaving-6, after-5)\n" +
           "advcl(died-2, leaving-6)\n" +
           "obj(leaving-6, office-7)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (PRP It)) (VP (VBZ is) (PP (NP (DT a) (NN bit)) (IN like) (S (VP (VBG straddling) (NP (DT a) (NN recliner)))))) (. .)))",
          "nsubj:outer(straddling-6, It-1)\n" +
           "cop(straddling-6, is-2)\n" +
           "det(bit-4, a-3)\n" +
           "obl:npmod(straddling-6, bit-4)\n" +
           "mark(straddling-6, like-5)\n" +
           "root(ROOT-0, straddling-6)\n" +
           "det(recliner-8, a-7)\n" +
           "obj(straddling-6, recliner-8)\n"},
         // a modifier between the conjunction and a VP conjunct
         // modifies that conjunct
         {TestType.BASIC,
          "(ROOT (S (NP (PRP He)) (VP (VP (VBZ dons) (NP (DT a) (NN cap))) (CC and) (, ,) (PP (IN for) (NP (NN fun))) (, ,) (VP (MD may) (VP (VB field) (NP (DT a) (NN team))))) (. .)))",
          "nsubj(dons-2, He-1)\n" +
           "root(ROOT-0, dons-2)\n" +
           "det(cap-4, a-3)\n" +
           "obj(dons-2, cap-4)\n" +
           "cc(field-11, and-5)\n" +
           "case(fun-8, for-7)\n" +
           "obl(field-11, fun-8)\n" +
           "aux(field-11, may-10)\n" +
           "conj(dons-2, field-11)\n" +
           "det(team-13, a-12)\n" +
           "obj(field-11, team-13)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (PRP He)) (VP (VP (VBZ dons) (NP (DT a) (NN cap))) (CC and) (PP (IN for) (NP (NN fun))) (VP (MD may) (VP (VB field) (NP (DT a) (NN team))))) (. .)))",
          "nsubj(dons-2, He-1)\n" +
           "root(ROOT-0, dons-2)\n" +
           "det(cap-4, a-3)\n" +
           "obj(dons-2, cap-4)\n" +
           "cc(field-9, and-5)\n" +
           "case(fun-7, for-6)\n" +
           "obl(field-9, fun-7)\n" +
           "aux(field-9, may-8)\n" +
           "conj(dons-2, field-9)\n" +
           "det(team-11, a-10)\n" +
           "obj(field-9, team-11)\n"},
         // VPs joined by a comma with no conjunction are conj
         {TestType.BASIC,
          "(ROOT (S (NP (NN Collision)) (VP (VP (VBZ kills) (NP (CD one))) (, ,) (VP (VBZ injures) (NP (CD 60)))) (. .)))",
          "nsubj(kills-2, Collision-1)\n" +
           "root(ROOT-0, kills-2)\n" +
           "obj(kills-2, one-3)\n" +
           "conj(kills-2, injures-5)\n" +
           "obj(injures-5, 60-6)\n"},
         // and share their subject in the enhanced graph
         {TestType.CC_PROCESSED,
          "(ROOT (S (NP (NN Collision)) (VP (VP (VBZ kills) (NP (CD one))) (, ,) (VP (VBZ injures) (NP (CD 60)))) (. .)))",
          "nsubj(kills-2, Collision-1)\n" +
           "nsubj(injures-5, Collision-1)\n" +
           "root(ROOT-0, kills-2)\n" +
           "obj(kills-2, one-3)\n" +
           "conj(kills-2, injures-5)\n" +
           "obj(injures-5, 60-6)\n"},
         // a gerund clause with its own subject after a gerund is a small clause
         {TestType.BASIC,
          "(ROOT (S (S (VP (VBG Seeing) (S (NP (PRP him)) (VP (VBG winning))))) (, ,) (NP (PRP I)) (VP (VBD smiled)) (. .)))",
          "advcl(smiled-6, Seeing-1)\n" +
           "obj(Seeing-1, him-2)\n" +
           "xcomp(Seeing-1, winning-3)\n" +
           "nsubj(smiled-6, I-5)\n" +
           "root(ROOT-0, smiled-6)\n"},
         // without a subject, it is still an adverbial
         {TestType.BASIC,
          "(ROOT (S (NP (PRP He)) (VP (VBZ is) (VP (VBG enjoying) (S (VP (VBG playing))))) (. .)))",
          "nsubj(enjoying-3, He-1)\n" +
           "aux(enjoying-3, is-2)\n" +
           "root(ROOT-0, enjoying-3)\n" +
           "advcl(enjoying-3, playing-4)\n"},
         // a fronted wh-adverb is the predicate of an empty copula
         {TestType.BASIC,
          "(ROOT (SBARQ (WHADVP (WRB Where)) (SQ (VBZ is) (NP (DT the) (NN station))) (. ?)))",
          "root(ROOT-0, Where-1)\n" +
           "cop(Where-1, is-2)\n" +
           "det(station-4, the-3)\n" +
           "nsubj(Where-1, station-4)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (PRP I)) (VP (VBP know) (SBAR (WHADVP (WRB where)) (S (NP (PRP he)) (VP (VBZ is))))) (. .)))",
          "nsubj(know-2, I-1)\n" +
           "root(ROOT-0, know-2)\n" +
           "ccomp(know-2, where-3)\n" +
           "nsubj(where-3, he-4)\n" +
           "cop(where-3, is-5)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (PRP We)) (VP (VBD knew) (SBAR (WHADVP (RB just) (WRB where)) (S (NP (PRP it)) (VP (VBD was))))) (. .)))",
          "nsubj(knew-2, We-1)\n" +
           "root(ROOT-0, knew-2)\n" +
           "advmod(where-4, just-3)\n" +
           "ccomp(knew-2, where-4)\n" +
           "nsubj(where-4, it-5)\n" +
           "cop(where-4, was-6)\n"},
         // how with an adjective in a WHADVP has the adjective as the head
         {TestType.BASIC,
          "(ROOT (S (NP (PRP We)) (VP (VBP know) (SBAR (WHADVP (WRB how) (JJ useful)) (S (NP (PRP it)) (VP (VBZ is))))) (. .)))",
          "nsubj(know-2, We-1)\n" +
           "root(ROOT-0, know-2)\n" +
           "advmod(useful-4, how-3)\n" +
           "ccomp(know-2, useful-4)\n" +
           "nsubj(useful-4, it-5)\n" +
           "cop(useful-4, is-6)\n"},
         // an adjunct where clause keeps the copula as its head
         {TestType.BASIC,
          "(ROOT (S (NP (NNS Rates)) (VP (MD will) (VP (VB stay) (SBAR (WHADVP (WRB where)) (S (NP (PRP they)) (VP (VBP are)))))) (. .)))",
          "nsubj(stay-3, Rates-1)\n" +
           "aux(stay-3, will-2)\n" +
           "root(ROOT-0, stay-3)\n" +
           "advmod(are-6, where-4)\n" +
           "nsubj(are-6, they-5)\n" +
           "advcl(stay-3, are-6)\n"},
         // a wh-adverb with a verb or another predicate stays an adjunct
         {TestType.BASIC,
          "(ROOT (SBARQ (WHADVP (WRB Where)) (SQ (VBP are) (NP (PRP you)) (VP (VBG going))) (. ?)))",
          "advmod(going-4, Where-1)\n" +
           "aux(going-4, are-2)\n" +
           "nsubj(going-4, you-3)\n" +
           "root(ROOT-0, going-4)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (PRP I)) (VP (VBP know) (SBAR (WHADVP (WRB when)) (S (NP (PRP it)) (VP (VBD was) (ADJP (JJ late)))))) (. .)))",
          "nsubj(know-2, I-1)\n" +
           "root(ROOT-0, know-2)\n" +
           "advmod(late-6, when-3)\n" +
           "nsubj(late-6, it-4)\n" +
           "cop(late-6, was-5)\n" +
           "ccomp(know-2, late-6)\n"},
         {TestType.BASIC,
          "(ROOT (SBARQ (WHPP (IN In) (WHNP (WDT which) (NN city))) (SQ (VBP do) (NP (PRP you)) (VP (VB live))) (. ?)))",
          "case(city-3, In-1)\n" +
           "det(city-3, which-2)\n" +
           "obl(live-6, city-3)\n" +
           "aux(live-6, do-4)\n" +
           "nsubj(live-6, you-5)\n" +
           "root(ROOT-0, live-6)\n"},
         {TestType.BASIC,
          "(ROOT (SBARQ (WHNP (WP What)) (SQ (VBD did) (NP (NNP Charles) (NNP Babbage)) (VP (VB invent))) (. ?)))",
          "obj(invent-5, What-1)\n" +
           "aux(invent-5, did-2)\n" +
           "compound(Babbage-4, Charles-3)\n" +
           "nsubj(invent-5, Babbage-4)\n" +
           "root(ROOT-0, invent-5)\n"},
         {TestType.BASIC,
          "(ROOT (SBARQ (WHNP (WP What)) (SQ (VBZ is) (NP (DT the) (NN esophagus)) (VP (VBN used) (PP (IN for)))) (. ?)))",
          "obl(used-5, What-1)\n" +
           "aux:pass(used-5, is-2)\n" +
           "det(esophagus-4, the-3)\n" +
           "nsubj:pass(used-5, esophagus-4)\n" +
           "root(ROOT-0, used-5)\n" +
           "case(What-1, for-6)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (PDT All) (DT the) (NNS boys)) (VP (VBP are) (ADVP (RB here))) (. .)))",
          "det:predet(boys-3, All-1)\n" +
           "det(boys-3, the-2)\n" +
           "nsubj(here-5, boys-3)\n" +
           "cop(here-5, are-4)\n" +
           "root(ROOT-0, here-5)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (CC Both) (NP (DT the) (NNS boys)) (CC and) (NP (DT the) (NNS girls))) (VP (VBP are) (ADVP (RB here))) (. .)))",
          "cc:preconj(boys-3, Both-1)\n" +
           "det(boys-3, the-2)\n" +
           "nsubj(here-8, boys-3)\n" +
           "cc(girls-6, and-4)\n" +
           "det(girls-6, the-5)\n" +
           "conj(boys-3, girls-6)\n" +
           "cop(here-8, are-7)\n" +
           "root(ROOT-0, here-8)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (PRP They)) (VP (VBD shut) (PRT (RP down)) (NP (DT the) (NN station))) (. .)))",
          "nsubj(shut-2, They-1)\n" +
           "root(ROOT-0, shut-2)\n" +
           "compound:prt(shut-2, down-3)\n" +
           "det(station-5, the-4)\n" +
           "obj(shut-2, station-5)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (NP (NNS Truffles)) (VP (VBN picked) (PP (IN during) (NP (DT the) (NN spring))))) (VP (VBP are) (ADJP (JJ tasty))) (. .)))",
          "nsubj(tasty-7, Truffles-1)\n" +
           "acl(Truffles-1, picked-2)\n" +
           "case(spring-5, during-3)\n" +
           "det(spring-5, the-4)\n" +
           "obl(picked-2, spring-5)\n" +
           "cop(tasty-7, are-6)\n" +
           "root(ROOT-0, tasty-7)\n"},
          //TODO: this should be flat(Mr, McAlipine)
         {TestType.BASIC,
          "(ROOT (S  (NP-SBJ-38 (DT Neither) (NP (PRP they) ) (CC nor) (NP (NNP Mr.) (NNP McAlpine) )) (VP (MD could) (VP (VB be) (VP (VBN reached) (NP (-NONE- *-38) ) (PP-PRP (IN for) (NP (NN comment) ))))) (. .) ))",
          "cc:preconj(they-2, Neither-1)\n" +
           "nsubj:pass(reached-8, they-2)\n" +
           "cc(McAlpine-5, nor-3)\n" +
           "compound(McAlpine-5, Mr.-4)\n" +
           "conj(they-2, McAlpine-5)\n" +
           "aux(reached-8, could-6)\n" +
           "aux:pass(reached-8, be-7)\n" +
           "root(ROOT-0, reached-8)\n" +
           "case(comment-10, for-9)\n" +
           "obl(reached-8, comment-10)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (NNP Xml) (NN field)) (VP (MD should) (VP (VB include) (NP (PDT both) (NP (DT the) (NN entity) (NN id)) (CC and) (NP (DT the) (NN entity) (NN name))) (SBAR (IN since) (S (NP (DT the) (NN entity) (NNS names)) (VP (VBP are) (RB not) (ADJP (JJ unique))))))) (. .)))",
          "compound(field-2, Xml-1)\n" +
           "nsubj(include-4, field-2)\n" +
           "aux(include-4, should-3)\n" +
           "root(ROOT-0, include-4)\n" +
           "cc:preconj(id-8, both-5)\n" +
           "det(id-8, the-6)\n" +
           "compound(id-8, entity-7)\n" +
           "obj(include-4, id-8)\n" +
           "cc(name-12, and-9)\n" +
           "det(name-12, the-10)\n" +
           "compound(name-12, entity-11)\n" +
           "conj(id-8, name-12)\n" +
           "mark(unique-19, since-13)\n" +
           "det(names-16, the-14)\n" +
           "compound(names-16, entity-15)\n" +
           "nsubj(unique-19, names-16)\n" +
           "cop(unique-19, are-17)\n" +
           "advmod(unique-19, not-18)\n" +
           "advcl(include-4, unique-19)\n"},
         {TestType.BASIC,
          "(ROOT (S (S (NP (DT The) (NN government)) (VP (VBZ counts) (NP (NN money)) (SBAR (IN as) (S (NP (PRP it)) (VP (VBZ is) (VP (VBN spent))))))) (: ;) (S (NP (NNP Dodge)) (VP (VBZ counts) (NP (NNS contracts)) (SBAR (WHADVP (WRB when)) (S (NP (PRP they)) (VP (VBP are) (VP (VBN awarded))))))) (. .)))",
          "det(government-2, The-1)\n" +
           "nsubj(counts-3, government-2)\n" +
           "root(ROOT-0, counts-3)\n" +
           "obj(counts-3, money-4)\n" +
           "mark(spent-8, as-5)\n" +
           "nsubj:pass(spent-8, it-6)\n" +
           "aux:pass(spent-8, is-7)\n" +
           "advcl(counts-3, spent-8)\n" +
           "nsubj(counts-11, Dodge-10)\n" +
           "parataxis(counts-3, counts-11)\n" +
           "obj(counts-11, contracts-12)\n" +
           "advmod(awarded-16, when-13)\n" +
           "nsubj:pass(awarded-16, they-14)\n" +
           "aux:pass(awarded-16, are-15)\n" +
           "advcl(counts-11, awarded-16)\n"},
         {TestType.BASIC,
          "( (S (CC But) (NP (PRP she)) (VP (VBD did) (RB n't) (VP (VB deserve) (S (VP (TO to) (VP (VB have) (S (NP (PRP$ her) (NN head)) (VP (VBN chopped) (PRT (RP off))))))))) (. .)))",
          "cc(deserve-5, But-1)\n" +
           "nsubj(deserve-5, she-2)\n" +
           "aux(deserve-5, did-3)\n" +
           "advmod(deserve-5, n't-4)\n" +
           "root(ROOT-0, deserve-5)\n" +
           "mark(have-7, to-6)\n" +
           "xcomp(deserve-5, have-7)\n" +
           "nmod:poss(head-9, her-8)\n" +
           "obj(have-7, head-9)\n" +
           "xcomp(have-7, chopped-10)\n" +
           "compound:prt(chopped-10, off-11)\n"},
         {TestType.BASIC,
          "( (S (NP (PRP I)) (VP (VBP like) (NP (NP (NNS dogs)) (CONJP (RB rather) (IN than)) (NP (NNS cats)))) (. .)))",
          "nsubj(like-2, I-1)\n" +
           "root(ROOT-0, like-2)\n" +
           "obj(like-2, dogs-3)\n" +
           "cc(cats-6, rather-4)\n" +
           "fixed(rather-4, than-5)\n" +
           "conj(dogs-3, cats-6)\n"},
         {TestType.BASIC,
          "( (S (NP (PRP I)) (VP (VBP like) (NP (NP (NN brandy)) (CONJP (RB not) (TO to) (VB mention)) (NP (NN cognac)))) (. .)))",
          "nsubj(like-2, I-1)\n" +
           "root(ROOT-0, like-2)\n" +
           "obj(like-2, brandy-3)\n" +
           "cc(cognac-7, not-4)\n" +
           "fixed(not-4, to-5)\n" +
           "fixed(not-4, mention-6)\n" +
           "conj(brandy-3, cognac-7)\n"},
         {TestType.BASIC,
          "( (S (NP (PRP I)) (VP (VBP like) (NP (CONJP (RB not) (RB only)) (NP (NNS cats)) (CONJP (CC but) (RB also)) (NP (NN dogs)))) (. .)))",
          "nsubj(like-2, I-1)\n" +
           "root(ROOT-0, like-2)\n" +
           "advmod(cats-5, not-3)\n" +
           "advmod(cats-5, only-4)\n" +
           "obj(like-2, cats-5)\n" +
           "cc(dogs-8, but-6)\n" +
           "advmod(dogs-8, also-7)\n" +
           "conj(cats-5, dogs-8)\n"},
         {TestType.BASIC,
          "( (S (NP (PRP He)) (VP (VBZ knows) (NP (DT the) (NML (JJ mechanical) (NN engineering)) (NN industry))) (. .)))",
          "nsubj(knows-2, He-1)\n" +
           "root(ROOT-0, knows-2)\n" +
           "det(industry-6, the-3)\n" +
           "amod(engineering-5, mechanical-4)\n" +
           "compound(industry-6, engineering-5)\n" +
           "obj(knows-2, industry-6)\n"},
         {TestType.BASIC,
          "( (SBARQ (WHNP (WP What) (NN weapon)) (SQ (VBZ is) (NP (DT the) (JJ mythological) (NN character) (NN Apollo)) (ADJP (RBS most) (JJ proficient) (PP (IN with)))) (. ?)))",
          "det(weapon-2, What-1)\n" +
           "obl(proficient-9, weapon-2)\n" +
           "cop(proficient-9, is-3)\n" +
           "det(Apollo-7, the-4)\n" +
           "amod(Apollo-7, mythological-5)\n" +
           "compound(Apollo-7, character-6)\n" +
           "nsubj(proficient-9, Apollo-7)\n" +
           "advmod(proficient-9, most-8)\n" +
           "root(ROOT-0, proficient-9)\n" +
           "case(weapon-2, with-10)\n"},
         {TestType.BASIC,
          "( (SINV (CC Nor) (VBP are) (NP (PRP you)) (ADJP (JJ free) (S (VP (TO to) (VP (VB reprint) (NP (JJ such) (NN material))))))) )",
          "cc(free-4, Nor-1)\n" +
           "cop(free-4, are-2)\n" +
           "nsubj(free-4, you-3)\n" +
           "root(ROOT-0, free-4)\n" +
           "mark(reprint-6, to-5)\n" +
           "xcomp(free-4, reprint-6)\n" +
           "amod(material-8, such-7)\n" +
           "obj(reprint-6, material-8)\n"},
         {TestType.BASIC,
          "(ROOT (SBARQ (WHNP (WHADJP (WRB How) (JJ many)) (NP (NNP James) (NNP Bond) (NNS novels))) (SQ (VBP are) (NP (EX there))) (. ?)))",
          "advmod(many-2, How-1)\n" +
           "amod(novels-5, many-2)\n" +
           "compound(novels-5, James-3)\n" +
           "compound(novels-5, Bond-4)\n" +
           "nsubj(are-6, novels-5)\n" +
           "root(ROOT-0, are-6)\n" +
           "expl(are-6, there-7)\n"},
         {TestType.BASIC,
          "( (S (NP (NP (NNS Investments)) (PP (IN in) (NP (NNP South) (NNP Africa)))) (VP (MD will) (VP (VB be) (VP (VBN excluded)))) (. .)))",
          "nsubj:pass(excluded-7, Investments-1)\n" +
           "case(Africa-4, in-2)\n" +
           "compound(Africa-4, South-3)\n" +
           "nmod(Investments-1, Africa-4)\n" +
           "aux(excluded-7, will-5)\n" +
           "aux:pass(excluded-7, be-6)\n" +
           "root(ROOT-0, excluded-7)\n"},
         {TestType.BASIC,
          "( (SINV (ADVP (RB Also)) (VP (VBN excluded)) (VP (MD will) (VP (VB be))) (NP (NP (NNS investments)) (PP (IN in) (NP (NNP South) (NNP Africa)))) (. .)))",
          "advmod(excluded-2, Also-1)\n" +
           "root(ROOT-0, excluded-2)\n" +
           "aux(excluded-2, will-3)\n" +
           "aux:pass(excluded-2, be-4)\n" +
           "nsubj:pass(excluded-2, investments-5)\n" +
           "case(Africa-8, in-6)\n" +
           "compound(Africa-8, South-7)\n" +
           "nmod(investments-5, Africa-8)\n"},
         {TestType.BASIC,
          "( (SINV (VP (VBG Defending) (NP (PRP$ their) (NNS ramparts))) (VP (VBP are)) (NP (NP (NNP Wall) (NNP Street) (POS 's)) (NNP Old) (NNP Guard)) (. .)))",
          "root(ROOT-0, Defending-1)\n" +
           "nmod:poss(ramparts-3, their-2)\n" +
           "obj(Defending-1, ramparts-3)\n" +
           "aux(Defending-1, are-4)\n" +
           "compound(Street-6, Wall-5)\n" +
           "nmod:poss(Guard-9, Street-6)\n" +
           "case(Street-6, 's-7)\n" +
           "compound(Guard-9, Old-8)\n" +
           "nsubj(Defending-1, Guard-9)\n"},
         {TestType.BASIC,
          "( (S (NP-SBJ (JJ Institutional) (NNS investors)) (ADVP (RB mostly)) (VP (VBD remained) (PP-LOC-PRD (IN on) (NP (DT the) (NNS sidelines))) (NP-TMP (NNP Tuesday))) (. .)))",
          "amod(investors-2, Institutional-1)\n" +
           "nsubj(remained-4, investors-2)\n" +
           "advmod(remained-4, mostly-3)\n" +
           "root(ROOT-0, remained-4)\n" +
           "case(sidelines-7, on-5)\n" +
           "det(sidelines-7, the-6)\n" +
           "obl(remained-4, sidelines-7)\n" +
           "obl:tmod(remained-4, Tuesday-8)\n"},
         {TestType.BASIC,
          "( (SQ (VBZ Is) (NP-SBJ (DT this)) (NP-PRD (NP (DT the) (NN future)) (PP (IN of) (NP (NN chamber) (NN music)))) (. ?)))",
          "cop(future-4, Is-1)\n" +
           "nsubj(future-4, this-2)\n" +
           "det(future-4, the-3)\n" +
           "root(ROOT-0, future-4)\n" +
           "case(music-7, of-5)\n" +
           "compound(music-7, chamber-6)\n" +
           "nmod(future-4, music-7)\n"},
         {TestType.BASIC,
          "( (SQ (VBZ Is) (NP-SBJ (DT the) (NN trouble)) (ADVP-PRD (RP over)) (. ?)))",
          "cop(over-4, Is-1)\n" +
           "det(trouble-3, the-2)\n" +
           "nsubj(over-4, trouble-3)\n" +
           "root(ROOT-0, over-4)\n"},
         {TestType.BASIC,
          "( (SBARQ (SBAR (IN Although) (S (NP (NNP Sue)) (VP (VBP is) (ADJP (JJ smart))))) (, ,) (WHNP (WP who)) (SQ (MD will) (VP (VB win))) (. ?)))",
          "mark(smart-4, Although-1)\n" +
           "nsubj(smart-4, Sue-2)\n" +
           "cop(smart-4, is-3)\n" +
           "advcl(win-8, smart-4)\n" +
           "nsubj(win-8, who-6)\n" +
           "aux(win-8, will-7)\n" +
           "root(ROOT-0, win-8)\n"},
         {TestType.BASIC,
          "(NP (NP (NNP Xerox))(, ,) (SBAR (WHNP (WHNP (WP$ whose) (JJ chief) (JJ executive) (NN officer))(, ,) (NP (NNP James) (NNP Gatward))(, ,)) (S (NP-SBJ (-NONE- *T*-1)) (VP (VBZ has) (VP (VBN resigned))))))",
          "root(ROOT-0, Xerox-1)\n" +
           "nmod:poss(officer-6, whose-3)\n" +
           "amod(officer-6, chief-4)\n" +
           "amod(officer-6, executive-5)\n" +
           "nsubj(resigned-12, officer-6)\n" +
           "compound(Gatward-9, James-8)\n" +
           "appos(officer-6, Gatward-9)\n" +
           "aux(resigned-12, has-11)\n" +
           "acl:relcl(Xerox-1, resigned-12)\n"},
         {TestType.BASIC,
          "(ROOT (S (NP (PRP He)) (VP (VBZ gets) (NP (PRP me)) (ADVP-TMP (DT every) (NN time))) (. .)))",
          "nsubj(gets-2, He-1)\n" +
           "root(ROOT-0, gets-2)\n" +
           "obj(gets-2, me-3)\n" +
           "det(time-5, every-4)\n" +
           "advmod(gets-2, time-5)\n"},
         {TestType.BASIC,
          "( (S (NP-SBJ (CC Both) (NP (NNP Mr.) (NNP Parenteau)) (CC and) (NP (NNP Ms.) (NNP Doyon))) (, ,) (ADVP (RB however)) (, ,) (VP (VBD were) (VP (VBG bleeding) (ADVP (RB badly)))) (. .)))",
          "cc:preconj(Parenteau-3, Both-1)\n" +
           "compound(Parenteau-3, Mr.-2)\n" +
           "nsubj(bleeding-11, Parenteau-3)\n" +
           "cc(Doyon-6, and-4)\n" +
           "compound(Doyon-6, Ms.-5)\n" +
           "conj(Parenteau-3, Doyon-6)\n" +
           "advmod(bleeding-11, however-8)\n" +
           "aux(bleeding-11, were-10)\n" +
           "root(ROOT-0, bleeding-11)\n" +
           "advmod(bleeding-11, badly-12)\n"},
         {TestType.BASIC,
           // This pattern of ADJP < RP without an intervening PRT occurs in the Web Treebank...
          "(NP-SBJ-1 (ADJP (ADJP (VBN Rusted) (RP out)) (CC and) (ADJP (JJ unsafe))) (NNS cars))",
          "amod(cars-5, Rusted-1)\n" +
           "compound:prt(Rusted-1, out-2)\n" +
           "cc(unsafe-4, and-3)\n" +
           "conj(Rusted-1, unsafe-4)\n" +
           "root(ROOT-0, cars-5)\n"},
         {TestType.BASIC,
          "( (S (NP-SBJ (PRP u)) (VP (VBP r) (VP (VBG holding) (NP (PRP it)) (ADVP (RB too) (RB tight))))))",
          "nsubj(holding-3, u-1)\n" +
           "aux(holding-3, r-2)\n" +
           "root(ROOT-0, holding-3)\n" +
           "obj(holding-3, it-4)\n" +
           "advmod(tight-6, too-5)\n" +
           "advmod(holding-3, tight-6)\n"},
         {TestType.BASIC,
          "( (S (NP-SBJ (PRP You)) (VP (MD should) (VP (GW e) (VB mail) (NP (PRP her)) (ADVP-TMP (RB sometimes)))) (. .)))",
          "nsubj(mail-4, You-1)\n" +
           "aux(mail-4, should-2)\n" +
           "goeswith(mail-4, e-3)\n" +
           "root(ROOT-0, mail-4)\n" +
           "obj(mail-4, her-5)\n" +
           "advmod(mail-4, sometimes-6)\n"},
         // with two xcomps under the control verb, the WH-word attaches to
         // the first of them, "do", where its trace is
         {TestType.BASIC,
          "(TOP (S (EDITED (CC and)) (CC and) (NP-SBJ (PRP it)) (VP (VBZ 's) (ADJP-PRD (RB very) (JJ specific) (PP (IN about) (SBAR-NOM (WHNP-2 (WP what)) (S (NP-SBJ-1 (DT the) (NNP United) (NNP States)) (VP (VBZ is) (VP (VBG willing) (S (NP-SBJ (-NONE- *PRO*-1)) (VP (TO to) (VP (VB do) (NP (-NONE- *T*-2))))) (INTJ (UH uh)) (S-PRP (NP-SBJ (-NONE- *PRO*-1)) (VP (TO to) (VP (VB take) (NP (DT a) (NN step)) (ADVP-DIR (RB forward) (PP (IN towards) (NP (PRP them))))))) (SBAR-ADV (SINV (MD should) (NP-SBJ (PRP they)) (VP (VB dismantle) (NP (NP (DT all) (PRP$ their) (JJ nuclear) (NNS programs)) (CC and) (NP (NP (PRP$ their) (NNS weapons)) (PP (IN of) (NP (JJ mass) (NN destruction))))))))))))))) (. /.)))",
          "reparandum(specific-6, and-1)\n" +
           "cc(specific-6, and-2)\n" +
           "conj(specific-6, it-3)\n" +
           "cop(specific-6, 's-4)\n" +
           "advmod(specific-6, very-5)\n" +
           "root(ROOT-0, specific-6)\n" +
           "mark(willing-13, about-7)\n" +
           "obj(do-15, what-8)\n" +
           "det(States-11, the-9)\n" +
           "compound(States-11, United-10)\n" +
           "nsubj(willing-13, States-11)\n" +
           "aux(willing-13, is-12)\n" +
           "advcl(specific-6, willing-13)\n" +
           "mark(do-15, to-14)\n" +
           "xcomp(willing-13, do-15)\n" +
           "discourse(willing-13, uh-16)\n" +
           "mark(take-18, to-17)\n" +
           "xcomp(willing-13, take-18)\n" +
           "det(step-20, a-19)\n" +
           "obj(take-18, step-20)\n" +
           "advmod(take-18, forward-21)\n" +
           "case(them-23, towards-22)\n" +
           "obl(forward-21, them-23)\n" +
           "aux(dismantle-26, should-24)\n" +
           "nsubj(dismantle-26, they-25)\n" +
           "advcl(willing-13, dismantle-26)\n" +
           "det:predet(programs-30, all-27)\n" +
           "nmod:poss(programs-30, their-28)\n" +
           "amod(programs-30, nuclear-29)\n" +
           "obj(dismantle-26, programs-30)\n" +
           "cc(weapons-33, and-31)\n" +
           "nmod:poss(weapons-33, their-32)\n" +
           "conj(programs-30, weapons-33)\n" +
           "case(destruction-36, of-34)\n" +
           "amod(destruction-36, mass-35)\n" +
           "nmod(weapons-33, destruction-36)\n"},
         // issue #832: every word gets a head, including the words after
         // the PRN in this FRAG
         {TestType.BASIC,
          "(TOP (FRAG (SBAR (WHNP (WP What)) (S (VP (VBZ 's) (ADJP (JJ interesting))))) (, ,) (PRN (S (NP (PRP I)) (VP (VBP mean)))) (, ,) (S (VP (VBG reading) (NP (DT the) (NN article)))) (, ,) (ADVP (RB basically)) (NP (NP (DT a) (NN lot)) (PP (IN of) (NP (DT the) (NNS celebrities)))) (VP (VBN paid) (PP (IN by) (NP (PRP him))) (S (VP (TO to) (VP (VB attend) (NP (NN charity) (NNS functions)))))) (. .)))",
          "nsubj(interesting-3, What-1)\n" +
           "cop(interesting-3, 's-2)\n" +
           "dep(lot-14, interesting-3)\n" +
           "nsubj(mean-6, I-5)\n" +
           "dep(lot-14, mean-6)\n" +
           "dep(lot-14, reading-8)\n" +
           "det(article-10, the-9)\n" +
           "obj(reading-8, article-10)\n" +
           "dep(lot-14, basically-12)\n" +
           "det(lot-14, a-13)\n" +
           "root(ROOT-0, lot-14)\n" +
           "case(celebrities-17, of-15)\n" +
           "det(celebrities-17, the-16)\n" +
           "nmod(lot-14, celebrities-17)\n" +
           "dep(lot-14, paid-18)\n" +
           "case(him-20, by-19)\n" +
           "obl(paid-18, him-20)\n" +
           "mark(attend-22, to-21)\n" +
           "xcomp(paid-18, attend-22)\n" +
           "compound(functions-24, charity-23)\n" +
           "obj(attend-22, functions-24)\n"},
         // issue #832: every word gets a head, including "apr-" inside the
         // EDITED node.  Nested EDITED nodes all attach to the same repair
         {TestType.BASIC,
          "(S (S (EDITED (EDITED (NP (PRP i))) (NP (PRP i))) (NP (PRP i)) (VP (VBP 'm) (VP (VBG going) (S (VP (TO to) (INTJ (UH uh)) (PRN (S (NP (PRP you)) (VP (VBP know)))) (EDITED (EDITED (VP (VB a-))) (PRN (S (NP (PRP you)) (VP (VBP know)))) (VP (VB apr-))) (VP (VB approach) (NP (PRP$ my) (INTJ (UH uh)) (PRN (S (NP (PRP you)) (VP (VBP know))))))))))))",
          "reparandum(i-3, i-1)\n" +
           "reparandum(i-3, i-2)\n" +
           "nsubj(going-5, i-3)\n" +
           "aux(going-5, 'm-4)\n" +
           "root(ROOT-0, going-5)\n" +
           "mark(approach-14, to-6)\n" +
           "discourse(approach-14, uh-7)\n" +
           "nsubj(know-9, you-8)\n" +
           "parataxis(approach-14, know-9)\n" +
           "reparandum(approach-14, a--10)\n" +
           "nsubj(know-12, you-11)\n" +
           "parataxis(apr--13, know-12)\n" +
           "reparandum(approach-14, apr--13)\n" +
           "xcomp(going-5, approach-14)\n" +
           "nmod:poss(know-18, my-15)\n" +
           "discourse(know-18, uh-16)\n" +
           "nsubj(know-18, you-17)\n" +
           "obj(approach-14, know-18)\n"},
         // an EDITED node with no repair of the same label attaches to the
         // head of its parent
         {TestType.BASIC,
          "(S (EDITED (S (NP (PRP I)) (VP (VBP think)))) (, ,) (NP (PRP I)) (VP (VBP think) (SBAR (IN that) (S (NP (PRP it)) (VP (VBZ works))))))",
          "nsubj(think-2, I-1)\n" +
           "reparandum(think-5, think-2)\n" +
           "nsubj(think-5, I-4)\n" +
           "root(ROOT-0, think-5)\n" +
           "mark(works-8, that-6)\n" +
           "nsubj(works-8, it-7)\n" +
           "ccomp(think-5, works-8)\n"},
         {TestType.BASIC,
          "(SQ (EDITED (SQ (VBD did) (NP (PRP you)))) (: -) (VBD did) (NP (PRP you)) (VP (VB put) (NP (PRP it))) (. ?))",
          "reparandum(put-6, did-1)\n" +
           "nsubj(did-1, you-2)\n" +
           "aux(put-6, did-4)\n" +
           "nsubj(put-6, you-5)\n" +
           "root(ROOT-0, put-6)\n" +
           "obj(put-6, it-7)\n"},
         // an EDITED node attaches to the next phrase with the same label
         {TestType.BASIC,
          "(S (NP (PRP we)) (VP (VBD looked) (EDITED (PP-LOC (IN in))) (, ,) (PP-LOC (IN in) (NP (DT the) (NNS parks)))))",
          "nsubj(looked-2, we-1)\n" +
           "root(ROOT-0, looked-2)\n" +
           "reparandum(parks-7, in-3)\n" +
           "case(parks-7, in-5)\n" +
           "det(parks-7, the-6)\n" +
           "obl(looked-2, parks-7)\n"},
         // when that next node is a single word, the EDITED node attaches
         // to the head of the parent instead
         {TestType.BASIC,
          "(S (NP (PRP it)) (VP (VBZ is) (PP (IN at) (NP (EDITED (DT the)) (DT the) (NN court)))))",
          "nsubj(court-6, it-1)\n" +
           "cop(court-6, is-2)\n" +
           "case(court-6, at-3)\n" +
           "reparandum(court-6, the-4)\n" +
           "det(court-6, the-5)\n" +
           "root(ROOT-0, court-6)\n"},
         // a one word EDITED node attaches to the next phrase which starts
         // with the same tag
         {TestType.BASIC,
          "(S (NP (PRP it)) (VP (VBZ is) (PP (IN at) (NP (EDITED (DT the)) (INTJ (UH uh)) (NP (DT the) (NN court))))))",
          "nsubj(court-7, it-1)\n" +
           "cop(court-7, is-2)\n" +
           "case(court-7, at-3)\n" +
           "reparandum(court-7, the-4)\n" +
           "discourse(court-7, uh-5)\n" +
           "det(court-7, the-6)\n" +
           "root(ROOT-0, court-7)\n"},
         // a filler inside an EDITED node is not its head
         {TestType.BASIC,
          "(S (NP (PRP they)) (VP (VP (VBD got) (NP (NN coffee))) (EDITED (CC and) (INTJ (UH um)) (CC and)) (CC and) (VP (VBD left))))",
          "nsubj(got-2, they-1)\n" +
           "root(ROOT-0, got-2)\n" +
           "obj(got-2, coffee-3)\n" +
           "reparandum(left-8, and-4)\n" +
           "discourse(and-4, um-5)\n" +
           "cc(and-4, and-6)\n" +
           "cc(left-8, and-7)\n" +
           "conj(got-2, left-8)\n"},
         {TestType.BASIC,
          "(S (NP (PRP it)) (VP (VBZ is) (PP (IN at) (NP (EDITED (INTJ (UH uh)) (DT the)) (NP (DT the) (NN court))))))",
          "nsubj(court-7, it-1)\n" +
           "cop(court-7, is-2)\n" +
           "case(court-7, at-3)\n" +
           "discourse(the-5, uh-4)\n" +
           "reparandum(court-7, the-5)\n" +
           "det(court-7, the-6)\n" +
           "root(ROOT-0, court-7)\n"},
         // when the head of the parent comes before the EDITED node, the
         // EDITED node attaches to the next phrase instead
         {TestType.BASIC,
          "(S (NP (DT these) (NNS people)) (VP (VBP lack) (NP (NP (DT the) (NN means)) (PP (IN of) (S (VP (VBG paying) (EDITED (XX %pw)) (, ,) (PRN (S (NP (PRP I)) (VP (VBP mean)))) (, ,) (NP (JJ high) (JJ rental) (NNS fees))))))))",
          "det(people-2, these-1)\n" +
           "nsubj(lack-3, people-2)\n" +
           "root(ROOT-0, lack-3)\n" +
           "det(means-5, the-4)\n" +
           "obj(lack-3, means-5)\n" +
           "mark(paying-7, of-6)\n" +
           "acl(means-5, paying-7)\n" +
           "reparandum(fees-15, %pw-8)\n" +
           "nsubj(mean-11, I-10)\n" +
           "parataxis(paying-7, mean-11)\n" +
           "amod(fees-15, high-13)\n" +
           "amod(fees-15, rental-14)\n" +
           "obj(paying-7, fees-15)\n"},
         {TestType.BASIC,
          "(S (NP (PRP she)) (VP (VBD talked) (PP (IN about) (NP (NP (PRP$ her) (NNS sisters)) (EDITED (CC and)) (PRN (S (NP (PRP you)) (VP (VBP know)))) (CC and) (NP (NNS things))))))",
          "nsubj(talked-2, she-1)\n" +
           "root(ROOT-0, talked-2)\n" +
           "case(sisters-5, about-3)\n" +
           "nmod:poss(sisters-5, her-4)\n" +
           "obl(talked-2, sisters-5)\n" +
           "reparandum(things-10, and-6)\n" +
           "nsubj(know-8, you-7)\n" +
           "dep(sisters-5, know-8)\n" +
           "cc(things-10, and-9)\n" +
           "conj(sisters-5, things-10)\n"},
         // the repair gets its governor only when the stranded nodes are
         // attached, after the EDITED node is already its reparandum.
         // Every word still gets a head
         {TestType.BASIC,
          "(TOP (S (NP (NNS houses)) (VP (VBP have) (NP (NNS leases)) (PP (IN at) (NP (NP (DT a) (JJ meager) (NN rate)) (, ,) (EDITED (XX %pw)) (NP (NP (DT an) (JJ old) (NN rate)) (, ,) (INTJ (UH uh)) (, ,) (SBAR (IN before) (S (NP (DT the) (NN rate)) (VP (VBD increased))))))))))",
          "nsubj(have-2, houses-1)\n" +
           "root(ROOT-0, have-2)\n" +
           "obj(have-2, leases-3)\n" +
           "case(rate-7, at-4)\n" +
           "det(rate-7, a-5)\n" +
           "amod(rate-7, meager-6)\n" +
           "obl(have-2, rate-7)\n" +
           "reparandum(rate-12, %pw-9)\n" +
           "det(rate-12, an-10)\n" +
           "amod(rate-12, old-11)\n" +
           "dep(rate-7, rate-12)\n" +
           "discourse(rate-12, uh-14)\n" +
           "mark(increased-19, before-16)\n" +
           "det(rate-18, the-17)\n" +
           "nsubj(increased-19, rate-18)\n" +
           "acl(rate-12, increased-19)\n"},
         // an EDITED node is not the head of a phrase with anything else in it,
         // and neither is a filler next to it
         {TestType.BASIC,
          "(ROOT (SBARQ (EDITED (WHNP (WP What))) (INTJ (UH uh)) (WHNP (WDT what) (NN kind) (PP (IN of)))))",
          "reparandum(kind-4, What-1)\n" +
           "discourse(kind-4, uh-2)\n" +
           "det(kind-4, what-3)\n" +
           "root(ROOT-0, kind-4)\n" +
           "acl(kind-4, of-5)\n"},
         // when a filler is the only other thing in the phrase, it is the head,
         // and the EDITED node is its reparandum
         {TestType.BASIC,
          "(ROOT (FRAG (EDITED (XX W-)) (INTJ (XX w-) (UH well) (UH yeah)) (. .)))",
          "reparandum(w--2, W--1)\n" +
           "root(ROOT-0, w--2)\n" +
           "dep(w--2, well-3)\n" +
           "dep(w--2, yeah-4)\n"},
         // a conjunction beside an EDITED node is not the head of the phrase
         // either
         {TestType.BASIC,
          "(ROOT (FRAG (EDITED (CC and) (INTJ (UH um)) (, ,)) (CC and) (S (VP (VBG trying) (NP (PRP it))))))",
          "reparandum(trying-5, and-1)\n" +
           "discourse(and-1, um-2)\n" +
           "cc(trying-5, and-4)\n" +
           "root(ROOT-0, trying-5)\n" +
           "obj(trying-5, it-6)\n"},
         // fillers between the EDITED node and the repair are skipped
         {TestType.BASIC,
          "(S (EDITED (NP (PRP i))) (INTJ (UH uh)) (NP (PRP we)) (VP (VBD left)))",
          "reparandum(we-3, i-1)\n" +
           "discourse(left-4, uh-2)\n" +
           "nsubj(left-4, we-3)\n" +
           "root(ROOT-0, left-4)\n"},
         {TestType.BASIC,
          "( (S (NP-SBJ (NN Interest)) (VP (VBZ is) (ADJP-PRD (ADJP (NP-ADV (DT a) (JJ great) (NN deal)) (JJR higher)) (SBAR (IN than) (S (NP-SBJ (PRP it)) (VP (VBD was) (ADJP-PRD (-NONE- *?*)) (ADVP-TMP (NP (DT a) (NN year)) (RB ago))))))) (. .)))",
          "nsubj(higher-6, Interest-1)\n" +
           "cop(higher-6, is-2)\n" +
           "det(deal-5, a-3)\n" +
           "amod(deal-5, great-4)\n" +
           "obl:npmod(higher-6, deal-5)\n" +
           "root(ROOT-0, higher-6)\n" +
           "mark(was-9, than-7)\n" +
           "nsubj(was-9, it-8)\n" +
           "ccomp(higher-6, was-9)\n" +
           "det(year-11, a-10)\n" +
           "obl:npmod(ago-12, year-11)\n" +
           "advmod(was-9, ago-12)\n"},
         {TestType.BASIC,
          "( (S (NP-SBJ (DT The) (NN strike)) (VP (MD may) (VP (VB have) (VP (VBN ended) (SBAR-TMP (ADVP (RB almost)) (IN before) (S (NP-SBJ (PRP it)) (VP (VBD began)))))))))",
          "det(strike-2, The-1)\n" +
           "nsubj(ended-5, strike-2)\n" +
           "aux(ended-5, may-3)\n" +
           "aux(ended-5, have-4)\n" +
           "root(ROOT-0, ended-5)\n" +
           "advmod(began-9, almost-6)\n" +
           "mark(began-9, before-7)\n" +
           "nsubj(began-9, it-8)\n" +
           "advcl(ended-5, began-9)\n"},
         {TestType.BASIC,
          "( (S (SBAR-ADV (IN Although) (S (VP (VBN set) (PP-LOC (IN in) (NP (NNP Japan)))))) (, ,) (NP-SBJ-2 (NP (DT the) (NN novel) (POS 's)) (NN texture)) (VP (VBZ is) (ADJP (JJ American))) (. .)))",
          "mark(set-2, Although-1)\n" +
           "advcl(American-11, set-2)\n" +
           "case(Japan-4, in-3)\n" +
           "obl(set-2, Japan-4)\n" +
           "det(novel-7, the-6)\n" +
           "nmod:poss(texture-9, novel-7)\n" +
           "case(novel-7, 's-8)\n" +
           "nsubj(American-11, texture-9)\n" +
           "cop(American-11, is-10)\n" +
           "root(ROOT-0, American-11)\n"},
        {TestType.BASIC,   // test the fallthrough relation when 's gets labeled VBZ
          "( (S (SBAR-ADV (IN Although) (S (VP (VBN set) (PP-LOC (IN in) (NP (NNP Japan)))))) (, ,) (NP-SBJ-2 (NP (DT the) (NN novel) (VBZ 's)) (NN texture)) (VP (VBZ is) (ADJP (JJ American))) (. .)))",
          "mark(set-2, Although-1)\n" +
           "advcl(American-11, set-2)\n" +
           "case(Japan-4, in-3)\n" +
           "obl(set-2, Japan-4)\n" +
           "det(novel-7, the-6)\n" +
           "nmod:poss(texture-9, novel-7)\n" +
           "case(novel-7, 's-8)\n" +
           "nsubj(American-11, texture-9)\n" +
           "cop(American-11, is-10)\n" +
           "root(ROOT-0, American-11)\n"},
        {TestType.BASIC,   // should also work when ’s gets labeled VBZ
          "( (S (SBAR-ADV (IN Although) (S (VP (VBN set) (PP-LOC (IN in) (NP (NNP Japan)))))) (, ,) (NP-SBJ-2 (NP (DT the) (NN novel) (VBZ ’s)) (NN texture)) (VP (VBZ is) (ADJP (JJ American))) (. .)))",
          "mark(set-2, Although-1)\n" +
           "advcl(American-11, set-2)\n" +
           "case(Japan-4, in-3)\n" +
           "obl(set-2, Japan-4)\n" +
           "det(novel-7, the-6)\n" +
           "nmod:poss(texture-9, novel-7)\n" +
           "case(novel-7, ’s-8)\n" +
           "nsubj(American-11, texture-9)\n" +
           "cop(American-11, is-10)\n" +
           "root(ROOT-0, American-11)\n"},
         {TestType.BASIC,
          "( (S-IMP (INTJ (UH please)) (NP-SBJ (-NONE- *PRO*)) (VP (VB specify) (NP (WDT which) (NML (NNP royal) (CC or) (NNP carnival)) (NN ship))) (NFP -LRB-:)))",
          "discourse(specify-2, please-1)\n" +
           "root(ROOT-0, specify-2)\n" +
           "det(ship-7, which-3)\n" +
           "compound(ship-7, royal-4)\n" +
           "cc(carnival-6, or-5)\n" +
           "conj(royal-4, carnival-6)\n" +
           "obj(specify-2, ship-7)\n" +
           "discourse(specify-2, (:-8)\n"},
         {TestType.BASIC,
          "(NP (DT those) (RRC (ADVP-TMP (RB still)) (PP-LOC (IN under) (NP (NNP GASB) (NNS rules)))))",
          "root(ROOT-0, those-1)\n" +
           "advmod(rules-5, still-2)\n" +
           "case(rules-5, under-3)\n" +
           "compound(rules-5, GASB-4)\n" +
           "acl:relcl(those-1, rules-5)\n"},
         {TestType.BASIC,
          "(NP (NP (DT the) (NN auction) (NN house)) (RRC (RRC (VP (VBN founded) (NP (-NONE- *)) (PP-LOC (IN in) (NP (NNP London))) (NP-TMP (CD 1744)))) (CC and) (RRC (ADVP-TMP (RB now)) (PP (IN under) (NP (NP (DT the) (NN umbrella)) (PP (IN of) (NP (NP (NNP Sotheby) (POS 's)) (NNPS Holdings) (NNP Inc.))))))))",
          "det(house-3, the-1)\n" +
           "compound(house-3, auction-2)\n" +
           "root(ROOT-0, house-3)\n" +
           "acl:relcl(house-3, founded-4)\n" +
           "case(London-6, in-5)\n" +
           "obl(founded-4, London-6)\n" +
           "obl:tmod(founded-4, 1744-7)\n" +
           "cc(umbrella-12, and-8)\n" +
           "advmod(umbrella-12, now-9)\n" +
           "case(umbrella-12, under-10)\n" +
           "det(umbrella-12, the-11)\n" +
           "conj(founded-4, umbrella-12)\n" +
           "case(Inc.-17, of-13)\n" +
           "nmod:poss(Inc.-17, Sotheby-14)\n" +
           "case(Sotheby-14, 's-15)\n" +
           "compound(Inc.-17, Holdings-16)\n" +
           "nmod(umbrella-12, Inc.-17)\n"},
         {TestType.BASIC, // tests a common mislabeling of 's
          "(NP (NP (DT the) (NN auction) (NN house)) (RRC (RRC (VP (VBN founded) (NP (-NONE- *)) (PP-LOC (IN in) (NP (NNP London))) (NP-TMP (CD 1744)))) (CC and) (RRC (ADVP-TMP (RB now)) (PP (IN under) (NP (NP (DT the) (NN umbrella)) (PP (IN of) (NP (NP (NNP Sotheby) (VBZ 's)) (NNPS Holdings) (NNP Inc.))))))))",
          "det(house-3, the-1)\n" +
           "compound(house-3, auction-2)\n" +
           "root(ROOT-0, house-3)\n" +
           "acl:relcl(house-3, founded-4)\n" +
           "case(London-6, in-5)\n" +
           "obl(founded-4, London-6)\n" +
           "obl:tmod(founded-4, 1744-7)\n" +
           "cc(umbrella-12, and-8)\n" +
           "advmod(umbrella-12, now-9)\n" +
           "case(umbrella-12, under-10)\n" +
           "det(umbrella-12, the-11)\n" +
           "conj(founded-4, umbrella-12)\n" +
           "case(Inc.-17, of-13)\n" +
           "nmod:poss(Inc.-17, Sotheby-14)\n" +
           "case(Sotheby-14, 's-15)\n" +
           "compound(Inc.-17, Holdings-16)\n" +
           "nmod(umbrella-12, Inc.-17)\n"},
         {TestType.BASIC, // tests a common mislabeling of ’s
          "(NP (NP (DT the) (NN auction) (NN house)) (RRC (RRC (VP (VBN founded) (NP (-NONE- *)) (PP-LOC (IN in) (NP (NNP London))) (NP-TMP (CD 1744)))) (CC and) (RRC (ADVP-TMP (RB now)) (PP (IN under) (NP (NP (DT the) (NN umbrella)) (PP (IN of) (NP (NP (NNP Sotheby) (VBZ ’s)) (NNPS Holdings) (NNP Inc.))))))))",
          "det(house-3, the-1)\n" +
           "compound(house-3, auction-2)\n" +
           "root(ROOT-0, house-3)\n" +
           "acl:relcl(house-3, founded-4)\n" +
           "case(London-6, in-5)\n" +
           "obl(founded-4, London-6)\n" +
           "obl:tmod(founded-4, 1744-7)\n" +
           "cc(umbrella-12, and-8)\n" +
           "advmod(umbrella-12, now-9)\n" +
           "case(umbrella-12, under-10)\n" +
           "det(umbrella-12, the-11)\n" +
           "conj(founded-4, umbrella-12)\n" +
           "case(Inc.-17, of-13)\n" +
           "nmod:poss(Inc.-17, Sotheby-14)\n" +
           "case(Sotheby-14, ’s-15)\n" +
           "compound(Inc.-17, Holdings-16)\n" +
           "nmod(umbrella-12, Inc.-17)\n"},
         // tough movement example
         {TestType.BASIC,
          "(S (NP-SBJ (NNS morcillas)) (VP (VBP are) (ADVP (RB basically)) (ADJP-PRD (JJ impossible) (SBAR (WHNP-1 (-NONE- *0*)) (S (NP-SBJ (-NONE- *PRO*)) (VP (TO to) (VP (VB find) (NP-1 (-NONE- *T*)) (PP-LOC (IN in) (NP (NNP California))))))))))",
          "nsubj(impossible-4, morcillas-1)\n" +
           "cop(impossible-4, are-2)\n" +
           "advmod(impossible-4, basically-3)\n" +
           "root(ROOT-0, impossible-4)\n" +
           "mark(find-6, to-5)\n" +
           "ccomp(impossible-4, find-6)\n" +
           "case(California-8, in-7)\n" +
           "obl(find-6, California-8)\n"},
         {TestType.BASIC,
          // S parataxis
          "( (S (S (NP-SBJ (-NONE- *)) (VP (VBP Do) (RB n't) (VP (VB wait)))) (: --) (S (NP-SBJ (-NONE- *)) (VP (VBP act) (ADVP-TMP (RB now)))) (. !)))",
          "aux(wait-3, Do-1)\n" +
           "advmod(wait-3, n't-2)\n" +
           "root(ROOT-0, wait-3)\n" +
           "parataxis(wait-3, act-5)\n" +
           "advmod(act-5, now-6)\n"},
         {TestType.BASIC,
          // Two tricky conjunctions with punctuation and/or interjections
          "( (S (NP-SBJ (DT The) (NNPS Parks) (NNP Council)) (VP (VBD wrote) (NP (DT the) (NNP BPCA)) (SBAR (IN that) (S (NP-SBJ (DT this) (ADJP (`` ``) (RB too) (`` `) (JJ private) ('' ') (: ...) (JJ exclusive) (, ,) ('' '') (JJ complex) (CC and) (JJ expensive)) (`` ``) (VBN enclosed) (NN garden)) (: ...) (VP (VBZ belongs) (PP-LOC-CLR (IN in) (NP (NP (RB almost) (DT any) (NN location)) (CC but) (NP (DT the) (NN waterfront)))))))) (. .) ('' '')))",
          "det(Council-3, The-1)\n" +
           "compound(Council-3, Parks-2)\n" +
           "nsubj(wrote-4, Council-3)\n" +
           "root(ROOT-0, wrote-4)\n" +
           "det(BPCA-6, the-5)\n" +
           "obj(wrote-4, BPCA-6)\n" +
           "mark(belongs-25, that-7)\n" +
           "det(garden-23, this-8)\n" +
           "advmod(private-12, too-10)\n" +
           "amod(garden-23, private-12)\n" +
           "conj(private-12, exclusive-15)\n" +
           "conj(private-12, complex-18)\n" +
           "cc(expensive-20, and-19)\n" +
           "conj(private-12, expensive-20)\n" +
           "amod(garden-23, enclosed-22)\n" +
           "nsubj(belongs-25, garden-23)\n" +
           "ccomp(wrote-4, belongs-25)\n" +
           "case(location-29, in-26)\n" +
           "advmod(location-29, almost-27)\n" +
           "det(location-29, any-28)\n" +
           "obl(belongs-25, location-29)\n" +
           "cc(waterfront-32, but-30)\n" +
           "det(waterfront-32, the-31)\n" +
           "conj(location-29, waterfront-32)\n"},
         {TestType.BASIC,
          "( (S (`` ``) (CC And) (NP-SBJ (PRP you)) (VP (MD ca) (RB n't) (VP (VB have) (S (NP-SBJ (NP (NNS taxpayers)) (VP (VBG coming) (PP-DIR (IN into) (NP (DT an) (NN audit))))) (VP (VBG hearing) (NP (`` `) (UH oohs) (: ') (CC and) (`` `) (UH ahs)))))) (. .) ('' ') ('' '')))",
          "cc(have-6, And-2)\n" +
           "nsubj(have-6, you-3)\n" +
           "aux(have-6, ca-4)\n" +
           "advmod(have-6, n't-5)\n" +
           "root(ROOT-0, have-6)\n" +
           "obj(have-6, taxpayers-7)\n" +
           "acl(taxpayers-7, coming-8)\n" +
           "case(audit-11, into-9)\n" +
           "det(audit-11, an-10)\n" +
           "obl(coming-8, audit-11)\n" +
           "xcomp(have-6, hearing-12)\n" +
           "obj(hearing-12, oohs-14)\n" +
           "cc(ahs-18, and-16)\n" +
           "conj(oohs-14, ahs-18)\n"},
         {TestType.BASIC,
          "( (S (NP-SBJ-1 (VBN Freed) (JJ black) (NNS nationalists)) (VP (VP (VBD resumed) (NP (JJ political) (NN activity)) (PP-LOC (IN in) (NP (NNP South) (NNP Africa)))) (CC and) (VP (VBD vowed) (S (NP-SBJ (-NONE- *-1)) (VP (TO to) (VP (VB fight) (PP-CLR (IN against) (NP (NN apartheid))))))) (, ,) (S-ADV (NP-SBJ (-NONE- *)) (VP (VBG raising) (NP (NP (NNS fears)) (PP (IN of) (NP (DT a) (JJ possible) (JJ white) (NN backlash))))))) (. .)))",
          "amod(nationalists-3, Freed-1)\n" +
           "amod(nationalists-3, black-2)\n" +
           "nsubj(resumed-4, nationalists-3)\n" +
           "root(ROOT-0, resumed-4)\n" +
           "amod(activity-6, political-5)\n" +
           "obj(resumed-4, activity-6)\n" +
           "case(Africa-9, in-7)\n" +
           "compound(Africa-9, South-8)\n" +
           "obl(resumed-4, Africa-9)\n" +
           "cc(vowed-11, and-10)\n" +
           "conj(resumed-4, vowed-11)\n" +
           "mark(fight-13, to-12)\n" +
           "xcomp(vowed-11, fight-13)\n" +
           "case(apartheid-15, against-14)\n" +
           "obl(fight-13, apartheid-15)\n" +
           "advcl(resumed-4, raising-17)\n" +
           "obj(raising-17, fears-18)\n" +
           "case(backlash-23, of-19)\n" +
           "det(backlash-23, a-20)\n" +
           "amod(backlash-23, possible-21)\n" +
           "amod(backlash-23, white-22)\n" +
           "nmod(fears-18, backlash-23)\n"},
         {TestType.BASIC,
          "( (S (S-NOM-SBJ (NP-SBJ-1 (-NONE- *)) (VP (VBG Being) (VP (VBN held) (S (NP-SBJ (-NONE- *-1)) (PP-PRD (ADVP (RB well)) (IN below) (NP (NN capacity))))))) (VP (VP (ADVP-MNR (RB greatly)) (VBZ irritates) (NP (PRP them))) (, ,) (CC and) (VP (VBZ has) (VP (VBN led) (PP-CLR (TO to) (NP (JJ widespread) (NN cheating)))))) (. .)))",
          "aux:pass(held-2, Being-1)\n" +
           "csubj(irritates-7, held-2)\n" +
           "advmod(capacity-5, well-3)\n" +
           "case(capacity-5, below-4)\n" +
           "obl(held-2, capacity-5)\n" +
           "advmod(irritates-7, greatly-6)\n" +
           "root(ROOT-0, irritates-7)\n" +
           "obj(irritates-7, them-8)\n" +
           "cc(led-12, and-10)\n" +
           "aux(led-12, has-11)\n" +
           "conj(irritates-7, led-12)\n" +
           "case(cheating-15, to-13)\n" +
           "amod(cheating-15, widespread-14)\n" +
           "obl(led-12, cheating-15)\n"},
         {TestType.BASIC,
          "( (S (NP-SBJ (PRP They)) (VP (VBD acquired) (NP (NP (NNS stakes)) (PP (IN in) (NP (NP (VBG bottling) (NNS companies)) (UCP-LOC (PP (IN in) (NP (DT the) (NNP U.S.))) (CC and) (ADVP (RB overseas))))))) (. .)))",
          "nsubj(acquired-2, They-1)\n" +
           "root(ROOT-0, acquired-2)\n" +
           "obj(acquired-2, stakes-3)\n" +
           "case(companies-6, in-4)\n" +
           "amod(companies-6, bottling-5)\n" +
           "nmod(stakes-3, companies-6)\n" +
           "case(U.S.-9, in-7)\n" +
           "det(U.S.-9, the-8)\n" +
           "nmod(companies-6, U.S.-9)\n" +
           "cc(overseas-11, and-10)\n" +
           "conj(U.S.-9, overseas-11)\n"},
           // This is the say-complement case that we don't yet handle, but might someday.
           //{TestType.BASIC,
           //  "( (SBAR (WHNP-9 (WDT Which)) (S (NP-SBJ (PRP I)) (ADVP-TMP (RB then)) (VP (VBD realized) (SBAR (-NONE- *0*) (S (NP-SBJ (PRP I)) (VP (VBD missed) (NP-9 (-NONE- *T*))))))) (. .)))",
           //  "obj(missed-6, Which-1)\n" +
           //   "nsubj(realized-4, I-2)\n" +
           //   "advmod(realized-4, then-3)\n" +
           //   "root(ROOT-0, realized-4)\n" +
           //   "nsubj(missed-6, I-5)\n" +
           //   "ccomp(realized-4, missed-6)\n"},
            {TestType.BASIC,
             "(ROOT (S (NP (PRP I)) (VP (VBD saw) (NP (NP (DT the) (NN woman)) (SBAR (WHNP (WP whom)) (S (NP (PRP you)) (VP (VBD gave) (NP (DT the) (NN package)) (PP (TO to))))))) (. .)))",
             "nsubj(saw-2, I-1)\n" +
              "root(ROOT-0, saw-2)\n" +
              "det(woman-4, the-3)\n" +
              "obj(saw-2, woman-4)\n" +
              "obl(gave-7, whom-5)\n" +
              "nsubj(gave-7, you-6)\n" +
              "acl:relcl(woman-4, gave-7)\n" +
              "det(package-9, the-8)\n" +
              "obj(gave-7, package-9)\n" +
              "case(whom-5, to-10)\n"},
            {TestType.BASIC,
             "( (S (NP-SBJ (PRP i)) (VP (VBP m) (ADJP-PRD (JJ fat)))))",
             "nsubj(fat-3, i-1)\n" +
              "cop(fat-3, m-2)\n" +
              "root(ROOT-0, fat-3)\n"},
             {TestType.BASIC,
              //this is a WHNP that gets converted rel to pobj in dependency postprocessing
              "(NP (NP (NNP Mr.) (NNP Laidig)) (, ,) (SBAR (WHNP-1 (WP whom)) (S (NP-SBJ (PRP he)) (VP (VBD referred) (PP-CLR (TO to) (NP (-NONE- *T*-1))) (PP-CLR (IN as) (NP (DT a) (NN friend)))))))",
              "compound(Laidig-2, Mr.-1)\n" +
               "root(ROOT-0, Laidig-2)\n" +
               "obl(referred-6, whom-4)\n" +
               "nsubj(referred-6, he-5)\n" +
               "acl:relcl(Laidig-2, referred-6)\n" +
               "case(whom-4, to-7)\n" +
               "case(friend-10, as-8)\n" +
               "det(friend-10, a-9)\n" +
               "obl(referred-6, friend-10)\n"},
            {TestType.BASIC,
             "( (SBARQ (WHNP-9 (WP what)) (SQ (VBZ does) (NP-SBJ (PRP it)) (VP (VB mean) (NP-9 (-NONE- *T*)) (SBAR-TMP (WHADVP-1 (WRB when)) (S (NP-SBJ (DT a) (JJ veiled) (NN chameleon) (NN egg)) (VP (VBZ is) (ADJP-PRD (JJ soft)) (ADVP-TMP-1 (-NONE- *T*))))))) (. ?)))",
             "obj(mean-4, what-1)\n" +
              "aux(mean-4, does-2)\n" +
              "nsubj(mean-4, it-3)\n" +
              "root(ROOT-0, mean-4)\n" +
              "advmod(soft-11, when-5)\n" +
              "det(egg-9, a-6)\n" +
              "amod(egg-9, veiled-7)\n" +
              "compound(egg-9, chameleon-8)\n" +
              "nsubj(soft-11, egg-9)\n" +
              "cop(soft-11, is-10)\n" +
              "advcl(mean-4, soft-11)\n"},
            {TestType.BASIC,
             "( (S (NP-SBJ (PRP it)) (VP (VBD wase) (RB nt) (VP (VBG going))) (. ....)))",
             "nsubj(going-4, it-1)\n" +
              "aux(going-4, wase-2)\n" +
              "advmod(going-4, nt-3)\n" +
              "root(ROOT-0, going-4)\n"},
            {TestType.BASIC,
             // Relative clauses used to not be recognized off NP-ADV or NP-TMP
             "( (S (NP-SBJ (DT An) (NN arbitrator) ) (VP (VP (VBD awarded) (NP (NNP Eastern) (NNPS Airlines) (NNS pilots) ) (NP (NP (QP (IN between) ($ $) (CD 60) (CD million) (CC and) ($ $) (CD 100) (CD million) ) (-NONE- *U*) ) (PP (IN in) (NP (JJ back) (NN pay) )))) (, ,) (NP-ADV (NP (DT a) (NN decision) ) (SBAR (WHNP-285 (WDT that) ) (S (NP-SBJ (-NONE- *T*-285) ) (VP (MD could) (VP (VB complicate) (NP (NP (DT the) (NN carrier) (POS 's) ) (NN bankruptcy-law) (NN reorganization) ))))))) (. .) ))",
             "det(arbitrator-2, An-1)\n" +
              "nsubj(awarded-3, arbitrator-2)\n" +
              "root(ROOT-0, awarded-3)\n" +
              "compound(pilots-6, Eastern-4)\n" +
              "compound(pilots-6, Airlines-5)\n" +
              "iobj(awarded-3, pilots-6)\n" +
              "advmod($-8, between-7)\n" +
              "obj(awarded-3, $-8)\n" +
              "compound(million-10, 60-9)\n" +
              "nummod($-8, million-10)\n" +
              "cc($-12, and-11)\n" +
              "conj($-8, $-12)\n" +
              "compound(million-14, 100-13)\n" +
              "nummod($-12, million-14)\n" +
              "case(pay-17, in-15)\n" +
              "amod(pay-17, back-16)\n" +
              "nmod($-8, pay-17)\n" +
              "det(decision-20, a-19)\n" +
              "obl:npmod(awarded-3, decision-20)\n" +
              "nsubj(complicate-23, that-21)\n" +
              "aux(complicate-23, could-22)\n" +
              "acl:relcl(decision-20, complicate-23)\n" +
              "det(carrier-25, the-24)\n" +
              "nmod:poss(reorganization-28, carrier-25)\n" +
              "case(carrier-25, 's-26)\n" +
              "compound(reorganization-28, bankruptcy-law-27)\n" +
              "obj(complicate-23, reorganization-28)\n"},
            // Check same regardless of ROOT or none and functional categories or none
            {TestType.BASIC,
             "(ROOT (S (NP (CD Two) (JJ former) (NNS ministers) ) (VP (VBD were) (ADJP (ADJP (ADVP (RB heavily) ) (VBN implicated) )) (PP (IN in) (NP (DT the) (NNP Koskotas) (NN affair) )))))",
             "nummod(ministers-3, Two-1)\n" +
              "amod(ministers-3, former-2)\n" +
              "nsubj:pass(implicated-6, ministers-3)\n" +
              "aux:pass(implicated-6, were-4)\n" +
              "advmod(implicated-6, heavily-5)\n" +
              "root(ROOT-0, implicated-6)\n" +
              "case(affair-10, in-7)\n" +
              "det(affair-10, the-8)\n" +
              "compound(affair-10, Koskotas-9)\n" +
              "obl(implicated-6, affair-10)\n"},
            {TestType.BASIC,
             "( (S (NP-SBJ (CD Two) (JJ former) (NNS ministers) ) (VP (VBD were) (ADJP-PRD (ADJP (ADVP (RB heavily) ) (VBN implicated) )) (PP-LOC (IN in) (NP (DT the) (NNP Koskotas) (NN affair) )))))",
             "nummod(ministers-3, Two-1)\n" +
              "amod(ministers-3, former-2)\n" +
              "nsubj:pass(implicated-6, ministers-3)\n" +
              "aux:pass(implicated-6, were-4)\n" +
              "advmod(implicated-6, heavily-5)\n" +
              "root(ROOT-0, implicated-6)\n" +
              "case(affair-10, in-7)\n" +
              "det(affair-10, the-8)\n" +
              "compound(affair-10, Koskotas-9)\n" +
              "obl(implicated-6, affair-10)\n"},
            {TestType.BASIC,
             "(NP-ADV (NP (DT The) (JJR more) (NNS accounts) ) (SBAR (WHNP-1 (-NONE- 0) ) (S (NP-SBJ (NNS customers) ) (VP (VBP have) (NP (-NONE- *T*-1) )))))",
             "det(accounts-3, The-1)\n" +
              "amod(accounts-3, more-2)\n" +
              "root(ROOT-0, accounts-3)\n" +
              "nsubj(have-5, customers-4)\n" +
              "acl:relcl(accounts-3, have-5)\n"},
            {TestType.BASIC,
             "(NP-ADV (NP-ADV (DT a) (NN-ADV lesson)) (VP (ADVP (RB once)) (VBN learned) (PP (IN by) (NP (NNP Henry) (NNP Kissinger)))))",
             "det(lesson-2, a-1)\n" +
              "root(ROOT-0, lesson-2)\n" +
              "advmod(learned-4, once-3)\n" +
              "acl(lesson-2, learned-4)\n" +
              "case(Kissinger-7, by-5)\n" +
              "compound(Kissinger-7, Henry-6)\n" +
              "obl(learned-4, Kissinger-7)\n"},
            {TestType.BASIC,
             // you get PP structures with a CC-as-IN for vs., plus, less, but
             "(NP (NP (NNP U.S.)) (PP (CC v.) (NP (NNP Hudson) (CC and) (NNP Goodwin))))",
             "root(ROOT-0, U.S.-1)\n" +
              "case(Hudson-3, v.-2)\n" +
              "nmod(U.S.-1, Hudson-3)\n" +
              "cc(Goodwin-5, and-4)\n" +
              "conj(Hudson-3, Goodwin-5)\n"},
            {TestType.BASIC,
             "(NP (NP (NN nothing)) (PP (CC but) (NP (PRP$ their) (NNS scratches))))",
             "root(ROOT-0, nothing-1)\n" +
              "case(scratches-4, but-2)\n" +
              "nmod:poss(scratches-4, their-3)\n" +
              "nmod(nothing-1, scratches-4)\n"},
            // You'd like this one to come out with an nsubj:pass, but there are many other cases that are tagging mistakes. Decide what to do
            //{TestType.BASIC,
            // "( (S-HLN (NP-SBJ-1 (NN ABORTION) (NN RULING)) (VP (VBN UPHELD) (NP (-NONE- *-1))) (: :)))",
            // "nn(RULING-2, ABORTION-1)\n" +
            //  "nsubj:pass(UPHELD-3, RULING-2)\n" +
            //  "root(ROOT-0, UPHELD-3)\n"},
            {TestType.BASIC,
             "(FRAG (ADVP (ADVP (RB So) (RB long)) (SBAR (IN as) (S (NP-SBJ (PRP you)) (VP (VBP do) (RB n't) (VP (VB look) (ADVP-DIR (RB down))))))) (. .))",
             "advmod(long-2, So-1)\n" +
              "root(ROOT-0, long-2)\n" +
              "mark(look-7, as-3)\n" +
              "nsubj(look-7, you-4)\n" +
              "aux(look-7, do-5)\n" +
              "advmod(look-7, n't-6)\n" +
              "advcl(long-2, look-7)\n" +
              "advmod(look-7, down-8)\n"},
            {TestType.BASIC,
              "(ROOT (S (NP (NNP Bill)) (VP (VBZ is) (PP (IN from) (NP (NNP California)))) (. .)))",
              "nsubj(California-4, Bill-1)\n" +
               "cop(California-4, is-2)\n" +
               "case(California-4, from-3)\n" +
               "root(ROOT-0, California-4)\n"},
            {TestType.BASIC,
              "( (SBARQ (WHNP (WDT What) (NN radio) (NN station)) (SQ (VBD did) (NP (NNP Paul) (NNP Harvey)) (VP (VB work) (PP (IN for)))) (. ?)))",
              "det(station-3, What-1)\n" +
               "compound(station-3, radio-2)\n" +
               "obl(work-7, station-3)\n" +
               "aux(work-7, did-4)\n" +
               "compound(Harvey-6, Paul-5)\n" +
               "nsubj(work-7, Harvey-6)\n" +
               "root(ROOT-0, work-7)\n" +
               "case(station-3, for-8)\n"},
            {TestType.BASIC,
              "((S (NP (NN Media) (NNS reports))(VP (VBP are)(NP (NP (DT a) (JJ poor) (NN approximation)) (PP (IN of) (NP (NN reality)))) (PP (IN because) (IN of) (NP (NP (DT the) (NN lack)) (PP (IN of) (NP (JJ good) (NNS sources)))))) (. .)))",
              "compound(reports-2, Media-1)\n" +
              "nsubj(approximation-6, reports-2)\n" +
              "cop(approximation-6, are-3)\n" +
              "det(approximation-6, a-4)\n" +
              "amod(approximation-6, poor-5)\n" +
              "root(ROOT-0, approximation-6)\n" +
              "case(reality-8, of-7)\n" +
              "nmod(approximation-6, reality-8)\n" +
              "case(lack-12, because-9)\n" +
              "fixed(because-9, of-10)\n" +
              "det(lack-12, the-11)\n" +
              "obl(approximation-6, lack-12)\n" +
              "case(sources-15, of-13)\n" +
              "amod(sources-15, good-14)\n" +
              "nmod(lack-12, sources-15)\n"},
            {TestType.BASIC,
              "((S (S-IMP (NP-SBJ (-NONE- *PRO*)) (VP (VP (VB Try) (S-NOM (NP-SBJ (-NONE- *PRO*)) (VP (VBG googling) (NP (PRP it))))) (CC or) (VP (VB type) (NP (PRP it)) (PP-CLR (IN into) (NP (NNP youtube)))))) (S (NP-SBJ (PRP you)) (VP (MD might) (VP (VB get) (ADJP-PRD (JJ lucky))))) (. .)))",
              "root(ROOT-0, Try-1)\n" +
               "xcomp(Try-1, googling-2)\n" +
               "obj(googling-2, it-3)\n" +
               "cc(type-5, or-4)\n" +
               "conj(Try-1, type-5)\n" +
               "obj(type-5, it-6)\n" +
               "case(youtube-8, into-7)\n" +
               "obl(type-5, youtube-8)\n" +
               "nsubj(get-11, you-9)\n" +
               "aux(get-11, might-10)\n" +
               "parataxis(Try-1, get-11)\n" +
               "xcomp(get-11, lucky-12)\n"},

            /* Added in 2019 to improve new treebank tokenization */
            {TestType.BASIC,
                    "( (S (NP (DT Some) (ADJP (NP (NN gun)) (HYPH -) (VBG toting)) (NNS guards)) (VP (VBD arrived)) (. .)))",
                    "det(guards-5, Some-1)\n" +
                            "obl(toting-4, gun-2)\n" +
                            "punct(toting-4, --3)\n" +
                            "amod(guards-5, toting-4)\n" +
                            "nsubj(arrived-6, guards-5)\n" +
                            "root(ROOT-0, arrived-6)\n"},
            {TestType.BASIC,
                    "( (S (NP (DT Some) (ADJP (NN gun) (HYPH -) (VBG toting)) (NNS guards)) (VP (VBD arrived)) (. .)))",
                    "det(guards-5, Some-1)\n" +
                            "obl(toting-4, gun-2)\n" +
                            "punct(toting-4, --3)\n" +
                            "amod(guards-5, toting-4)\n" +
                            "nsubj(arrived-6, guards-5)\n" +
                            "root(ROOT-0, arrived-6)\n"},
            {TestType.BASIC,
                    "( (S (NP (PRP She)) (VP (VBD asked) (NP (DT the) (NN man)) (S (VP (TO to) (VP (VB leave))))) (. .)))",
                    "nsubj(asked-2, She-1)\n" +
                            "root(ROOT-0, asked-2)\n" +
                            "det(man-4, the-3)\n" +
                            "obj(asked-2, man-4)\n" +
                            "mark(leave-6, to-5)\n" +
                            "xcomp(asked-2, leave-6)\n"},

            /* Test the various verb "to be" cases in statements, questions, and imperatives. */
            {TestType.BASIC,
              "(ROOT (S (NP (NNP Sue)) (VP (VBZ is) (VP (VBG speaking))) (. .)))",
              "nsubj(speaking-3, Sue-1)\n" +
               "aux(speaking-3, is-2)\n" +
               "root(ROOT-0, speaking-3)\n"},
             {TestType.NON_COLLAPSED,
              "(ROOT (S (NP (NNP Sue)) (VP (VBZ is) (VP (VBG speaking))) (. .)))",
              "nsubj(speaking-3, Sue-1)\n" +
               "aux(speaking-3, is-2)\n" +
               "root(ROOT-0, speaking-3)\n"},
             {TestType.BASIC,
              "(ROOT (SBARQ (WHNP (WP Who)) (SQ (VBZ is)  (VP (VBG speaking))) (. ?)))",
              "nsubj(speaking-3, Who-1)\n" +
               "aux(speaking-3, is-2)\n" +
               "root(ROOT-0, speaking-3)\n"},
             {TestType.NON_COLLAPSED,
              "(ROOT (SBARQ (WHNP (WP Who)) (SQ (VBZ is)  (VP (VBG speaking))) (. ?)))",
              "nsubj(speaking-3, Who-1)\n" +
               "aux(speaking-3, is-2)\n" +
               "root(ROOT-0, speaking-3)\n"},
             {TestType.BASIC,
              "(ROOT (S (VP (VB Be) (ADJP (JJ honest))) (. .)))",
              "cop(honest-2, Be-1)\n" +
               "root(ROOT-0, honest-2)\n"},
             {TestType.NON_COLLAPSED,
              "(ROOT (S (VP (VB Be) (ADJP (JJ honest))) (. .)))",
              "cop(honest-2, Be-1)\n" +
               "root(ROOT-0, honest-2)\n"},
             {TestType.BASIC,
              "(ROOT (SBARQ (WHNP (WP What) ) (SQ (VBZ is) (NP (PRP he) ) (VP (VBG doing)))))",
              "obj(doing-4, What-1)\n" +
               "aux(doing-4, is-2)\n" +
               "nsubj(doing-4, he-3)\n" +
               "root(ROOT-0, doing-4)\n"},
             {TestType.NON_COLLAPSED,
              "(ROOT (SBARQ (WHNP (WP What) ) (SQ (VBZ is) (NP (PRP he) ) (VP (VBG doing)))))",
              "obj(doing-4, What-1)\n" +
               "aux(doing-4, is-2)\n" +
               "nsubj(doing-4, he-3)\n" +
               "root(ROOT-0, doing-4)\n"},
             {TestType.BASIC,
              "(ROOT (SBARQ (WHNP (WP What) ) (SQ (VBP am) (NP (PRP I) ) (VP (VBG doing) (PP (IN in) (NP (NNP Jackson) (NNP Hole) )))) (. ?) ))",
              "obj(doing-4, What-1)\n" +
               "aux(doing-4, am-2)\n" +
               "nsubj(doing-4, I-3)\n" +
               "root(ROOT-0, doing-4)\n" +
               "case(Hole-7, in-5)\n" +
               "compound(Hole-7, Jackson-6)\n" +
               "obl(doing-4, Hole-7)\n"},
             {TestType.NON_COLLAPSED,
              "(ROOT (SBARQ (WHNP (WP What) ) (SQ (VBP am) (NP (PRP I) ) (VP (VBG doing) (PP (IN in) (NP (NNP Jackson) (NNP Hole) )))) (. ?) ))",
              "obj(doing-4, What-1)\n" +
               "aux(doing-4, am-2)\n" +
               "nsubj(doing-4, I-3)\n" +
               "root(ROOT-0, doing-4)\n" +
               "case(Hole-7, in-5)\n" +
               "compound(Hole-7, Jackson-6)\n" +
               "obl(doing-4, Hole-7)\n"},
             {TestType.BASIC,
              "(ROOT (SBARQ (WHNP (WP Who)) (SQ (VBP am) (NP (PRP I)) (S (VP (TO to) (VP (VB judge))))) (. ?)))",
              "root(ROOT-0, Who-1)\n" +
               "cop(Who-1, am-2)\n" +
               "nsubj(Who-1, I-3)\n" +
               "mark(judge-5, to-4)\n" +
               "advcl(Who-1, judge-5)\n"}, //advcl??
             {TestType.NON_COLLAPSED,
              "(ROOT (SBARQ (WHNP (WP Who)) (SQ (VBP am) (NP (PRP I)) (S (VP (TO to) (VP (VB judge))))) (. ?)))",
              "root(ROOT-0, Who-1)\n" +
               "cop(Who-1, am-2)\n" +
               "nsubj(Who-1, I-3)\n" +
               "mark(judge-5, to-4)\n" +
               "advcl(Who-1, judge-5)\n"},
             {TestType.BASIC,
              "(ROOT (S (NP (NNP Bill)) (VP (VBZ is) (NP (DT an) (JJ honest) (NN man))) (. .)))",
              "nsubj(man-5, Bill-1)\n" +
               "cop(man-5, is-2)\n" +
               "det(man-5, an-3)\n" +
               "amod(man-5, honest-4)\n" +
               "root(ROOT-0, man-5)\n"},
             {TestType.NON_COLLAPSED,
              "(ROOT (S (NP (NNP Bill)) (VP (VBZ is) (NP (DT an) (JJ honest) (NN man))) (. .)))",
              "nsubj(man-5, Bill-1)\n" +
               "cop(man-5, is-2)\n" +
               "det(man-5, an-3)\n" +
               "amod(man-5, honest-4)\n" +
               "root(ROOT-0, man-5)\n"},
             {TestType.BASIC,
              "(ROOT (SBARQ (WHNP (WP What) (NN dignity) ) (SQ (VBZ is) (NP (EX there)) (PP (IN in) (NP (DT that) ))) (. ?)))",
              "det(dignity-2, What-1)\n" +
               "nsubj(is-3, dignity-2)\n" +
               "root(ROOT-0, is-3)\n" +
               "expl(is-3, there-4)\n" +
               "case(that-6, in-5)\n" +
               "obl(is-3, that-6)\n"},
             {TestType.NON_COLLAPSED,
              "(ROOT (SBARQ (WHNP (WP What) (NN dignity) ) (SQ (VBZ is) (NP (EX there)) (PP (IN in) (NP (DT that) ))) (. ?)))",
              "det(dignity-2, What-1)\n" +
               "nsubj(is-3, dignity-2)\n" +
               "root(ROOT-0, is-3)\n" +
               "expl(is-3, there-4)\n" +
               "case(that-6, in-5)\n" +
               "obl(is-3, that-6)\n"},
             {TestType.BASIC,
              "(ROOT (S (NP (NN Hand-holding) ) (VP (VBZ is) (VP (VBG becoming) (NP (DT an) (NN investment-banking) (NN job) (NN requirement) ))) (. .) ))",
              "nsubj(becoming-3, Hand-holding-1)\n" +
               "aux(becoming-3, is-2)\n" +
               "root(ROOT-0, becoming-3)\n" +
               "det(requirement-7, an-4)\n" +
               "compound(requirement-7, investment-banking-5)\n" +
               "compound(requirement-7, job-6)\n" +
               "xcomp(becoming-3, requirement-7)\n"},
             {TestType.NON_COLLAPSED,
              "(ROOT (S (NP (NN Hand-holding) ) (VP (VBZ is) (VP (VBG becoming) (NP (DT an) (NN investment-banking) (NN job) (NN requirement) ))) (. .) ))",
              "nsubj(becoming-3, Hand-holding-1)\n" +
               "aux(becoming-3, is-2)\n" +
               "root(ROOT-0, becoming-3)\n" +
               "det(requirement-7, an-4)\n" +
               "compound(requirement-7, investment-banking-5)\n" +
               "compound(requirement-7, job-6)\n" +
               "xcomp(becoming-3, requirement-7)\n"},
             {TestType.BASIC,
              "(ROOT (SBARQ (WHNP (WP What)) (SQ (VBZ is) (ADJP (JJ wrong) (PP (IN with) (S (VP (VBG expecting) (NP (NN pizza))))))) (. ?)))",
              "nsubj(wrong-3, What-1)\n" +
               "cop(wrong-3, is-2)\n" +
               "root(ROOT-0, wrong-3)\n" +
               "mark(expecting-5, with-4)\n" +
               "advcl(wrong-3, expecting-5)\n" +
               "obj(expecting-5, pizza-6)\n"},
             {TestType.NON_COLLAPSED,
              "(ROOT (SBARQ (WHNP (WP What)) (SQ (VBZ is) (ADJP (JJ wrong) (PP (IN with) (S (VP (VBG expecting) (NP (NN pizza))))))) (. ?)))",
              "nsubj(wrong-3, What-1)\n" +
               "cop(wrong-3, is-2)\n" +
               "root(ROOT-0, wrong-3)\n" +
               "mark(expecting-5, with-4)\n" +
               "advcl(wrong-3, expecting-5)\n" +
               "obj(expecting-5, pizza-6)\n"},
             {TestType.BASIC,
              "(ROOT (SBARQ (WHNP (WP Who) ) (SQ (VBZ is) (VP (VBG going) (S (VP (TO to) (VP (VB carry) (NP (DT the) (NN water) )))))) (. ?)))",
              "nsubj(going-3, Who-1)\n" +
               "aux(going-3, is-2)\n" +
               "root(ROOT-0, going-3)\n" +
               "mark(carry-5, to-4)\n" +
               "xcomp(going-3, carry-5)\n" +
               "det(water-7, the-6)\n" +
               "obj(carry-5, water-7)\n"},
             {TestType.NON_COLLAPSED,
              "(ROOT (S (VP (VB Do) (RB n't) (VP (VB make) (S (NP (NNP Peters)) (VP (VB wait))))) (. .)))",
              "aux(make-3, Do-1)\n" +
               "advmod(make-3, n't-2)\n" +
               "root(ROOT-0, make-3)\n" +
               "obj(make-3, Peters-4)\n" +
               "nsubj:xsubj(wait-5, Peters-4)\n" +
               "xcomp(make-3, wait-5)\n"},
             {TestType.NON_COLLAPSED,
              "(ROOT (S (NP (PRP They)) (VP (VBD painted) (NP (DT the) (NN door)) (ADJP (JJ red))) (. .)))",
              "nsubj(painted-2, They-1)\n" +
               "root(ROOT-0, painted-2)\n" +
               "det(door-4, the-3)\n" +
               "obj(painted-2, door-4)\n" +
               "nsubj:xsubj(red-5, door-4)\n" +
               "xcomp(painted-2, red-5)\n"},
             {TestType.NON_COLLAPSED,
              "(ROOT (S (NP (PRP They)) (VP (VBD heard) (PP (IN about) (NP (NN asbestos))) (S (VP (VBG having) (NP (NNS properties))))) (. .)))",
              "nsubj(heard-2, They-1)\n" +
               "root(ROOT-0, heard-2)\n" +
               "case(asbestos-4, about-3)\n" +
               "obl(heard-2, asbestos-4)\n" +
               "xcomp(heard-2, having-5)\n" +
               "obj(having-5, properties-6)\n"},
             {TestType.NON_COLLAPSED,
              "(ROOT (SBARQ (WHNP (WP Who) ) (SQ (VBZ is) (VP (VBG going) (S (VP (TO to) (VP (VB carry) (NP (DT the) (NN water) )))))) (. ?)))",
              "nsubj(going-3, Who-1)\n" +
               "nsubj:xsubj(carry-5, Who-1)\n" +
               "aux(going-3, is-2)\n" +
               "root(ROOT-0, going-3)\n" +
               "mark(carry-5, to-4)\n" +
               "xcomp(going-3, carry-5)\n" +
               "det(water-7, the-6)\n" +
               "obj(carry-5, water-7)\n"},
             {TestType.BASIC,
              "(ROOT (SBARQ (WHNP (WP What)) (SQ (VBP am) (NP (PRP I)) (VP (VBG doing) (S (VP (VBG dating) (NP (PRP her)))))) (. ?)))",
              "obj(doing-4, What-1)\n" +
               "aux(doing-4, am-2)\n" +
               "nsubj(doing-4, I-3)\n" +
               "root(ROOT-0, doing-4)\n" +
               "advcl(doing-4, dating-5)\n" +
               "obj(dating-5, her-6)\n"},
             {TestType.NON_COLLAPSED,
              "(ROOT (SBARQ (WHNP (WP What)) (SQ (VBP am) (NP (PRP I)) (VP (VBG doing) (S (VP (VBG dating) (NP (PRP her)))))) (. ?)))",
              "obj(doing-4, What-1)\n" +
               "aux(doing-4, am-2)\n" +
               "nsubj(doing-4, I-3)\n" +
               "root(ROOT-0, doing-4)\n" +
               "advcl(doing-4, dating-5)\n" +
               "obj(dating-5, her-6)\n"},
             {TestType.BASIC,
              "(ROOT (SBARQ (WHNP (WP What)) (SQ (VBZ is) (NP (DT that))) (. ?)))",
              "root(ROOT-0, What-1)\n" +
               "cop(What-1, is-2)\n" +
               "nsubj(What-1, that-3)\n"},
             {TestType.NON_COLLAPSED,
              "(ROOT (SBARQ (WHNP (WP What)) (SQ (VBZ is) (NP (DT that))) (. ?)))",
              "root(ROOT-0, What-1)\n" +
               "cop(What-1, is-2)\n" +
               "nsubj(What-1, that-3)\n"},
             {TestType.BASIC,
              "(ROOT (SBARQ (WHNP (WP Who)) (SQ (VBZ is) (NP (NNP John))) (. ?)))",
              "root(ROOT-0, Who-1)\n" +
               "cop(Who-1, is-2)\n" +
               "nsubj(Who-1, John-3)\n"},
             {TestType.NON_COLLAPSED,
              "(ROOT (SBARQ (WHNP (WP Who)) (SQ (VBZ is) (NP (NNP John))) (. ?)))",
              "root(ROOT-0, Who-1)\n" +
               "cop(Who-1, is-2)\n" +
               "nsubj(Who-1, John-3)\n"},
             {TestType.BASIC,
              "(ROOT (SBARQ (WHNP (WDT What) (NN dog)) (SQ (VP (VBZ is) (VP (VBG barking) (ADVP (RB so) (RB loudly))))) (. ?)))",
              "det(dog-2, What-1)\n" +
               "nsubj(barking-4, dog-2)\n" +
               "aux(barking-4, is-3)\n" +
               "root(ROOT-0, barking-4)\n" +
               "advmod(loudly-6, so-5)\n" +
               "advmod(barking-4, loudly-6)\n"},
             {TestType.NON_COLLAPSED,
              "(ROOT (SBARQ (WHNP (WDT What) (NN dog)) (SQ (VP (VBZ is) (VP (VBG barking) (ADVP (RB so) (RB loudly))))) (. ?)))",
              "det(dog-2, What-1)\n" +
               "nsubj(barking-4, dog-2)\n" +
               "aux(barking-4, is-3)\n" +
               "root(ROOT-0, barking-4)\n" +
               "advmod(loudly-6, so-5)\n" +
               "advmod(barking-4, loudly-6)\n"},
             {TestType.BASIC,
              "(ROOT (SBARQ (WHNP (WP Who)) (SQ (VP (VBZ is) (VP (VBG barking) (ADVP (RB so) (RB much))))) (. ?)))",
              "nsubj(barking-3, Who-1)\n" +
               "aux(barking-3, is-2)\n" +
               "root(ROOT-0, barking-3)\n" +
               "advmod(much-5, so-4)\n" +
               "advmod(barking-3, much-5)\n"},
             {TestType.NON_COLLAPSED,
              "(ROOT (SBARQ (WHNP (WP Who)) (SQ (VP (VBZ is) (VP (VBG barking) (ADVP (RB so) (RB much))))) (. ?)))",
              "nsubj(barking-3, Who-1)\n" +
               "aux(barking-3, is-2)\n" +
               "root(ROOT-0, barking-3)\n" +
               "advmod(much-5, so-4)\n" +
               "advmod(barking-3, much-5)\n"},
             {TestType.BASIC,
              "(ROOT (SBARQ (WHADVP (WRB Why)) (SQ (VBZ is) (NP (NNP Dave)) (VP (VBG becoming) (NP (DT a) (NN problem)))) (. ?)))",
              "advmod(becoming-4, Why-1)\n" +
               "aux(becoming-4, is-2)\n" +
               "nsubj(becoming-4, Dave-3)\n" +
               "root(ROOT-0, becoming-4)\n" +
               "det(problem-6, a-5)\n" +
               "xcomp(becoming-4, problem-6)\n"},
             {TestType.NON_COLLAPSED,
              "(ROOT (SBARQ (WHADVP (WRB Why)) (SQ (VBZ is) (NP (NNP Dave)) (VP (VBG becoming) (NP (DT a) (NN problem)))) (. ?)))",
              "advmod(becoming-4, Why-1)\n" +
               "aux(becoming-4, is-2)\n" +
               "nsubj(becoming-4, Dave-3)\n" +
               "root(ROOT-0, becoming-4)\n" +
               "det(problem-6, a-5)\n" +
               "xcomp(becoming-4, problem-6)\n"},
             {TestType.BASIC,
              "(ROOT (SBARQ (WHNP (WP What)) (SQ (VBZ is) (NP (NNP UAL) (NN stock) ) (ADJP (NN worth) )) (. ?)))",
              "obj(worth-5, What-1)\n" +
               "cop(worth-5, is-2)\n" +
               "compound(stock-4, UAL-3)\n" +
               "nsubj(worth-5, stock-4)\n" +
               "root(ROOT-0, worth-5)\n"},
             {TestType.NON_COLLAPSED,
              "(ROOT (SBARQ (WHNP (WP What)) (SQ (VBZ is) (NP (NNP UAL) (NN stock) ) (ADJP (NN worth) )) (. ?)))",
              "obj(worth-5, What-1)\n" +
               "cop(worth-5, is-2)\n" +
               "compound(stock-4, UAL-3)\n" +
               "nsubj(worth-5, stock-4)\n" +
               "root(ROOT-0, worth-5)\n"},
             {TestType.BASIC,
              "(ROOT (SBARQ (WHNP (WP Who)) (SQ (VBP am) (NP (PRP I)) ) (. ?)))",
              "root(ROOT-0, Who-1)\n" +
               "cop(Who-1, am-2)\n" +
               "nsubj(Who-1, I-3)\n"},
             {TestType.NON_COLLAPSED,
              "(ROOT (SBARQ (WHNP (WP Who)) (SQ (VBP am) (NP (PRP I)) ) (. ?)))",
              "root(ROOT-0, Who-1)\n" +
               "cop(Who-1, am-2)\n" +
               "nsubj(Who-1, I-3)\n"},
             {TestType.BASIC,
              "(ROOT (SBARQ (WHNP (WP Who)) (SQ (VP (VBD told) (NP (PRP him)))) (. ?)))",
              "nsubj(told-2, Who-1)\n" +
               "root(ROOT-0, told-2)\n" +
               "obj(told-2, him-3)\n"},
             {TestType.NON_COLLAPSED,
              "(ROOT (SBARQ (WHNP (WP Who)) (SQ (VP (VBD told) (NP (PRP him)))) (. ?)))",
              "nsubj(told-2, Who-1)\n" +
               "root(ROOT-0, told-2)\n" +
               "obj(told-2, him-3)\n"},
             {TestType.BASIC,
              "(ROOT (S (NP (NNP Sue)) (VP (VBZ is) (NP (DT a) (NN lawyer))) (. .)))",
              "nsubj(lawyer-4, Sue-1)\n" +
               "cop(lawyer-4, is-2)\n" +
               "det(lawyer-4, a-3)\n" +
               "root(ROOT-0, lawyer-4)\n"},
             {TestType.NON_COLLAPSED,
              "(ROOT (S (NP (NNP Sue)) (VP (VBZ is) (NP (DT a) (NN lawyer))) (. .)))",
              "nsubj(lawyer-4, Sue-1)\n" +
               "cop(lawyer-4, is-2)\n" +
               "det(lawyer-4, a-3)\n" +
               "root(ROOT-0, lawyer-4)\n"},
             {TestType.BASIC,
              "(ROOT (S (NP (NNP Sue)) (VP (VBZ is) (ADJP (JJ intelligent))) (. .)))",
              "nsubj(intelligent-3, Sue-1)\n" +
               "cop(intelligent-3, is-2)\n" +
               "root(ROOT-0, intelligent-3)\n"},
             {TestType.NON_COLLAPSED,
              "(ROOT (S (NP (NNP Sue)) (VP (VBZ is) (ADJP (JJ intelligent))) (. .)))",
              "nsubj(intelligent-3, Sue-1)\n" +
               "cop(intelligent-3, is-2)\n" +
               "root(ROOT-0, intelligent-3)\n"},
             {TestType.BASIC,
              "(ROOT (SBARQ (WHNP (WP Who)) (SQ (VBZ is) (ADJP (JJ nervous))) (. ?)))",
              "nsubj(nervous-3, Who-1)\n" +
               "cop(nervous-3, is-2)\n" +
               "root(ROOT-0, nervous-3)\n"},
             {TestType.NON_COLLAPSED,
              "(ROOT (SBARQ (WHNP (WP Who)) (SQ (VBZ is) (ADJP (JJ nervous))) (. ?)))",
              "nsubj(nervous-3, Who-1)\n" +
               "cop(nervous-3, is-2)\n" +
               "root(ROOT-0, nervous-3)\n"},
             {TestType.BASIC,
              "(ROOT (S (NP (EX There)) (VP (VBZ is) (NP (NP (DT a) (NN cow))) (PP (IN in) (NP (DT the) (NN field)))) (. .)))",
              "expl(is-2, There-1)\n" +
               "root(ROOT-0, is-2)\n" +
               "det(cow-4, a-3)\n" +
               "nsubj(is-2, cow-4)\n" +
               "case(field-7, in-5)\n" +
               "det(field-7, the-6)\n" +
               "obl(is-2, field-7)\n"},
             {TestType.NON_COLLAPSED,
              "(ROOT (S (NP (EX There)) (VP (VBZ is) (NP (NP (DT a) (NN cow))) (PP (IN in) (NP (DT the) (NN field)))) (. .)))",
              "expl(is-2, There-1)\n" +
               "root(ROOT-0, is-2)\n" +
               "det(cow-4, a-3)\n" +
               "nsubj(is-2, cow-4)\n" +
               "case(field-7, in-5)\n" +
               "det(field-7, the-6)\n" +
               "obl(is-2, field-7)\n"},
             {TestType.BASIC,
              "(ROOT (SBARQ (WHNP (WP What)) (SQ (VBZ is) (NP (EX there)) (PP (IN in) (NP (DT the) (NN field)))) (. ?)))",
              "nsubj(is-2, What-1)\n" +
               "root(ROOT-0, is-2)\n" +
               "expl(is-2, there-3)\n" +
               "case(field-6, in-4)\n" +
               "det(field-6, the-5)\n" +
               "obl(is-2, field-6)\n"},
             {TestType.NON_COLLAPSED,
              "(ROOT (SBARQ (WHNP (WP What)) (SQ (VBZ is) (NP (EX there)) (PP (IN in) (NP (DT the) (NN field)))) (. ?)))",
              "nsubj(is-2, What-1)\n" +
               "root(ROOT-0, is-2)\n" +
               "expl(is-2, there-3)\n" +
               "case(field-6, in-4)\n" +
               "det(field-6, the-5)\n" +
               "obl(is-2, field-6)\n"},
             {TestType.BASIC,
              "(ROOT (SINV (ADVP (RB Here)) (VP (VBP are)) (NP (DT some) (NNS bags))))",
              "root(ROOT-0, Here-1)\n" +
               "cop(Here-1, are-2)\n" +
               "det(bags-4, some-3)\n" +
               "nsubj(Here-1, bags-4)\n"},
             {TestType.NON_COLLAPSED,
              "(ROOT (SINV (ADVP (RB Here)) (VP (VBP are)) (NP (DT some) (NNS bags))))",
              "root(ROOT-0, Here-1)\n" +
               "cop(Here-1, are-2)\n" +
               "det(bags-4, some-3)\n" +
               "nsubj(Here-1, bags-4)\n"},
             {TestType.BASIC,
              "(ROOT (S (NP (PRP He)) (VP (VBZ is) (PP (IN in) (NP (DT the) (NN garden))))))",
              "nsubj(garden-5, He-1)\n" +
               "cop(garden-5, is-2)\n" +
               "case(garden-5, in-3)\n" +
               "det(garden-5, the-4)\n" +
               "root(ROOT-0, garden-5)\n"},
             {TestType.NON_COLLAPSED,
              "(ROOT (S (NP (PRP He)) (VP (VBZ is) (PP (IN in) (NP (DT the) (NN garden))))))",
              "nsubj(garden-5, He-1)\n" +
               "cop(garden-5, is-2)\n" +
               "case(garden-5, in-3)\n" +
               "det(garden-5, the-4)\n" +
               "root(ROOT-0, garden-5)\n"},
             {TestType.BASIC,
              "(ROOT (SBARQ (WHNP (WP What)) (SQ (VBZ 's) (PP (IN on) (NP (DT the) (NN test)))) (. ?)))",
              "nsubj(test-5, What-1)\n" +
               "cop(test-5, 's-2)\n" +
               "case(test-5, on-3)\n" +
               "det(test-5, the-4)\n" +
               "root(ROOT-0, test-5)\n"},
             {TestType.NON_COLLAPSED,
              "(ROOT (SBARQ (WHNP (WP What)) (SQ (VBZ 's) (PP (IN on) (NP (DT the) (NN test)))) (. ?)))",
              "nsubj(test-5, What-1)\n" +
               "cop(test-5, 's-2)\n" +
               "case(test-5, on-3)\n" +
               "det(test-5, the-4)\n" +
               "root(ROOT-0, test-5)\n"},
             // a fronted WHPP goes after the subject, where it is the predicate
             {TestType.BASIC,
              "(ROOT (SBARQ (WHPP (IN In) (WHNP (WDT which) (NN city))) (SQ (VBZ is) (NP (NP (NNP John) (POS 's)) (NN laptop)) (PP (IN on) (NP (DT the) (NN evening)))) (. ?)))",
              "case(city-3, In-1)\n" +
               "det(city-3, which-2)\n" +
               "root(ROOT-0, city-3)\n" +
               "cop(city-3, is-4)\n" +
               "nmod:poss(laptop-7, John-5)\n" +
               "case(John-5, 's-6)\n" +
               "nsubj(city-3, laptop-7)\n" +
               "case(evening-10, on-8)\n" +
               "det(evening-10, the-9)\n" +
               "obl(city-3, evening-10)\n"},
             // a fronted WHNP with a stranded preposition is the predicate
             {TestType.BASIC,
              "(ROOT (SBARQ (WHNP (WRB How) (JJ much)) (SQ (VBD was) (NP (DT the) (NN check)) (PP (IN for))) (. ?)))",
              "advmod(much-2, How-1)\n" +
               "root(ROOT-0, much-2)\n" +
               "cop(much-2, was-3)\n" +
               "det(check-5, the-4)\n" +
               "nsubj(much-2, check-5)\n" +
               "case(much-2, for-6)\n"},
             // a wh-determiner and a noun is the predicate, as in EWT's
             // "What countries are the best to travel to?"
             {TestType.BASIC,
              "(ROOT (SBARQ (WHNP (WDT Which) (NN one)) (SQ (VBZ is) (NP (PRP yours))) (. ?)))",
              "det(one-2, Which-1)\n" +
               "root(ROOT-0, one-2)\n" +
               "cop(one-2, is-3)\n" +
               "nsubj(one-2, yours-4)\n"},
             // a WHNP subject with a PP or ADJP predicate
             {TestType.BASIC,
              "(ROOT (SBARQ (WHNP (WP What)) (SQ (VBZ 's) (PP (IN on) (NP (PRP$ my) (NN calendar))) (PP (IN for) (NP (NNP Friday)))) (. ?)))",
              "nsubj(calendar-5, What-1)\n" +
               "cop(calendar-5, 's-2)\n" +
               "case(calendar-5, on-3)\n" +
               "nmod:poss(calendar-5, my-4)\n" +
               "root(ROOT-0, calendar-5)\n" +
               "case(Friday-7, for-6)\n" +
               "obl(calendar-5, Friday-7)\n"},
             {TestType.BASIC,
              "(ROOT (SBARQ (WHNP (WDT Which) (NN car)) (SQ (VBZ is) (ADJP (JJS fastest))) (. ?)))",
              "det(car-2, Which-1)\n" +
               "nsubj(fastest-4, car-2)\n" +
               "cop(fastest-4, is-3)\n" +
               "root(ROOT-0, fastest-4)\n"},
             {TestType.BASIC,
              "(ROOT (SBARQ (WHADVP (WRB Why)) (SQ (VBZ is) (NP (DT the) (NN dog)) (ADJP (JJ pink))) (. ?)))",
              "advmod(pink-5, Why-1)\n" +
               "cop(pink-5, is-2)\n" +
               "det(dog-4, the-3)\n" +
               "nsubj(pink-5, dog-4)\n" +
               "root(ROOT-0, pink-5)\n"},
             {TestType.NON_COLLAPSED,
              "(ROOT (SBARQ (WHADVP (WRB Why)) (SQ (VBZ is) (NP (DT the) (NN dog)) (ADJP (JJ pink))) (. ?)))",
              "advmod(pink-5, Why-1)\n" +
               "cop(pink-5, is-2)\n" +
               "det(dog-4, the-3)\n" +
               "nsubj(pink-5, dog-4)\n" +
               "root(ROOT-0, pink-5)\n"},
             {TestType.BASIC,
              "(ROOT (S (NP (DT The) (NN dog)) (VP (VBZ is) (ADJP (JJ pink))) (. .)))",
              "det(dog-2, The-1)\n" +
               "nsubj(pink-4, dog-2)\n" +
               "cop(pink-4, is-3)\n" +
               "root(ROOT-0, pink-4)\n"},
             {TestType.NON_COLLAPSED,
              "(ROOT (S (NP (DT The) (NN dog)) (VP (VBZ is) (ADJP (JJ pink))) (. .)))",
              "det(dog-2, The-1)\n" +
               "nsubj(pink-4, dog-2)\n" +
               "cop(pink-4, is-3)\n" +
               "root(ROOT-0, pink-4)\n"},
             // This tree is incorrect, but we added a rule to cover it so
             // parsers which get this incorrect result (that is, the Charniak/Brown parser) don't get bad
             // dependencies
             {TestType.BASIC,
              "(ROOT (SBARQ (WHNP (WDT What) (NN disease)) (SQ (VP (VBZ causes) (NP (NN pain)))) (. ?)))",
              "det(disease-2, What-1)\n" +
               "nsubj(causes-3, disease-2)\n" +
               "root(ROOT-0, causes-3)\n" +
               "obj(causes-3, pain-4)\n"},
             {TestType.NON_COLLAPSED,
              "(ROOT (SBARQ (WHNP (WDT What) (NN disease)) (SQ (VP (VBZ causes) (NP (NN pain)))) (. ?)))",
              "det(disease-2, What-1)\n" +
               "nsubj(causes-3, disease-2)\n" +
               "root(ROOT-0, causes-3)\n" +
               "obj(causes-3, pain-4)\n"},
             {TestType.BASIC,
              "(ROOT (SBARQ (WHNP (WDT What) (NN disease)) (SQ (VBZ causes) (NP (NN pain))) (. ?)))",
              "det(disease-2, What-1)\n" +
               "nsubj(causes-3, disease-2)\n" +
               "root(ROOT-0, causes-3)\n" +
               "obj(causes-3, pain-4)\n"},
             {TestType.NON_COLLAPSED,
              "(ROOT (SBARQ (WHNP (WDT What) (NN disease)) (SQ (VBZ causes) (NP (NN pain))) (. ?)))",
              "det(disease-2, What-1)\n" +
               "nsubj(causes-3, disease-2)\n" +
               "root(ROOT-0, causes-3)\n" +
               "obj(causes-3, pain-4)\n"},
             {TestType.BASIC,
              "(ROOT (S (VP (VB Be) (VP (VBG waiting) (PP (IN in) (NP (NN line))) (PP-TMP (IN at) (NP (CD 3) (NN p.m.))))) (. !)))",
              "aux(waiting-2, Be-1)\n" +
               "root(ROOT-0, waiting-2)\n" +
               "case(line-4, in-3)\n" +
               "obl(waiting-2, line-4)\n" +
               "case(p.m.-7, at-5)\n" +
               "nummod(p.m.-7, 3-6)\n" +
               "obl(waiting-2, p.m.-7)\n"},
             {TestType.NON_COLLAPSED,
              "(ROOT (S (VP (VB Be) (VP (VBG waiting) (PP (IN in) (NP (NN line))) (PP-TMP (IN at) (NP (CD 3) (NN p.m.))))) (. !)))",
              "aux(waiting-2, Be-1)\n" +
               "root(ROOT-0, waiting-2)\n" +
               "case(line-4, in-3)\n" +
               "obl(waiting-2, line-4)\n" +
               "case(p.m.-7, at-5)\n" +
               "nummod(p.m.-7, 3-6)\n" +
               "obl(waiting-2, p.m.-7)\n"},
             {TestType.BASIC,
              "(ROOT (S (VP (VB Be) (NP (DT a) (NN man))) (. !)))",
              "cop(man-3, Be-1)\n" +
               "det(man-3, a-2)\n" +
               "root(ROOT-0, man-3)\n"},
             {TestType.NON_COLLAPSED,
              "(ROOT (S (VP (VB Be) (NP (DT a) (NN man))) (. !)))",
              "cop(man-3, Be-1)\n" +
               "det(man-3, a-2)\n" +
               "root(ROOT-0, man-3)\n"},
             {TestType.BASIC,
              "(ROOT (SBARQ (RB So) (WHNP (WP what)) (SQ (VBZ is) (NP (NNP Santa) (NNP Fe) ) (ADJP (IN worth) )) (. ?) ))",
              "advmod(worth-6, So-1)\n" +
               "obj(worth-6, what-2)\n" +
               "cop(worth-6, is-3)\n" +
               "compound(Fe-5, Santa-4)\n" +
               "nsubj(worth-6, Fe-5)\n" +
               "root(ROOT-0, worth-6)\n"},
             {TestType.NON_COLLAPSED,
              "(ROOT (SBARQ (RB So) (WHNP (WP what)) (SQ (VBZ is) (NP (NNP Santa) (NNP Fe) ) (ADJP (IN worth) )) (. ?) ))",
              "advmod(worth-6, So-1)\n" +
               "obj(worth-6, what-2)\n" +
               "cop(worth-6, is-3)\n" +
               "compound(Fe-5, Santa-4)\n" +
               "nsubj(worth-6, Fe-5)\n" +
               "root(ROOT-0, worth-6)\n"},
             {TestType.BASIC,
              "(ROOT (SBARQ (WHNP (WP What)) (SQ (VBZ is) (NP (NP (PRP$ your) (NN sister) (POS 's)) (NN name))) (. ?)))",
              "root(ROOT-0, What-1)\n" +
               "cop(What-1, is-2)\n" +
               "nmod:poss(sister-4, your-3)\n" +
               "nmod:poss(name-6, sister-4)\n" +
               "case(sister-4, 's-5)\n" +
               "nsubj(What-1, name-6)\n"},
             {TestType.NON_COLLAPSED,
              "(ROOT (SBARQ (WHNP (WP What)) (SQ (VBZ is) (NP (NP (PRP$ your) (NN sister) (POS 's)) (NN name))) (. ?)))",
              "root(ROOT-0, What-1)\n" +
               "cop(What-1, is-2)\n" +
               "nmod:poss(sister-4, your-3)\n" +
               "nmod:poss(name-6, sister-4)\n" +
               "case(sister-4, 's-5)\n" +
               "nsubj(What-1, name-6)\n"},
             {TestType.BASIC,
              "(ROOT (SBARQ (WHNP (WP What)) (SQ (VBZ is) (NP (NP (DT the) (NN fear)) (PP (IN of) (NP (NNS cockroaches)))) (VP (VBN called))) (. ?)))",
              "obj(called-7, What-1)\n" +
               "aux:pass(called-7, is-2)\n" +
               "det(fear-4, the-3)\n" +
               "nsubj:pass(called-7, fear-4)\n" +
               "case(cockroaches-6, of-5)\n" +
               "nmod(fear-4, cockroaches-6)\n" +
               "root(ROOT-0, called-7)\n"},
             {TestType.NON_COLLAPSED,
              "(ROOT (SBARQ (WHNP (WP What)) (SQ (VBZ is) (NP (NP (DT the) (NN fear)) (PP (IN of) (NP (NNS cockroaches)))) (VP (VBN called))) (. ?)))",
              "obj(called-7, What-1)\n" +
               "aux:pass(called-7, is-2)\n" +
               "det(fear-4, the-3)\n" +
               "nsubj:pass(called-7, fear-4)\n" +
               "case(cockroaches-6, of-5)\n" +
               "nmod(fear-4, cockroaches-6)\n" +
               "root(ROOT-0, called-7)\n"},


             /* Basic relations with copulae being the head. */
             {TestType.COPULA_HEAD,
               "(ROOT (S (NP (NNP Reagan)) (VP (VBZ has) (VP (VBN died))) (. .)))",
               "nsubj(died-3, Reagan-1)\n" +
                "aux(died-3, has-2)\n" +
                "root(ROOT-0, died-3)\n"},
              {TestType.COPULA_HEAD,
               "(ROOT (S (NP (NNP Kennedy)) (VP (VBZ has) (VP (VBN been) (VP (VBN killed)))) (. .)))",
               "nsubj:pass(killed-4, Kennedy-1)\n" +
                "aux(killed-4, has-2)\n" +
                "aux:pass(killed-4, been-3)\n" +
                "root(ROOT-0, killed-4)\n"},
              {TestType.COPULA_HEAD,
               "(ROOT (S (NP (NNP Bill)) (VP (VBZ is) (NP (DT an) (JJ honest) (NN man))) (. .)))",
               "nsubj(is-2, Bill-1)\n" +
                "root(ROOT-0, is-2)\n" +
                "det(man-5, an-3)\n" +
                "amod(man-5, honest-4)\n" +
                "xcomp(is-2, man-5)\n"},
              {TestType.COPULA_HEAD,
               "(ROOT (S (NP (NNP Bill)) (VP (VBZ is) (ADJP (JJ big) (CC and) (JJ honest))) (. .)))",
               "nsubj(is-2, Bill-1)\n" +
                "root(ROOT-0, is-2)\n" +
                "xcomp(is-2, big-3)\n" +
                "cc(honest-5, and-4)\n" +
                "conj(big-3, honest-5)\n"},
              {TestType.COPULA_HEAD,
               "(ROOT (S (NP (NNP Clinton)) (VP (VBD defeated) (NP (NNP Dole))) (. .)))",
               "nsubj(defeated-2, Clinton-1)\n" +
                "root(ROOT-0, defeated-2)\n" +
                "obj(defeated-2, Dole-3)\n"},
              {TestType.COPULA_HEAD,
               "(ROOT (S (SBAR (WHNP (WP What)) (S (NP (PRP she)) (VP (VBD said)))) (VP (VBZ is) (ADJP (JJ untrue))) (. .)))",
               "obj(said-3, What-1)\n" +
                "nsubj(said-3, she-2)\n" +
                "csubj(is-4, said-3)\n" +
                "root(ROOT-0, is-4)\n" +
                "xcomp(is-4, untrue-5)\n"},
              {TestType.COPULA_HEAD,
               "(ROOT (S (NP (NNP Dole)) (VP (VBD was) (VP (VBN defeated) (PP (IN by) (NP (NNP Clinton))))) (. .)))",
               "nsubj:pass(defeated-3, Dole-1)\n" +
                "aux:pass(defeated-3, was-2)\n" +
                "root(ROOT-0, defeated-3)\n" +
                "case(Clinton-5, by-4)\n" +
                "obl(defeated-3, Clinton-5)\n"},
              {TestType.COPULA_HEAD,
               "(ROOT (S (NP (PRP I)) (VP (VBP like) (S (VP (TO to) (VP (VB swim))))) (. .)))",
               "nsubj(like-2, I-1)\n" +
                "root(ROOT-0, like-2)\n" +
                "mark(swim-4, to-3)\n" +
                "xcomp(like-2, swim-4)\n"},
              {TestType.COPULA_HEAD,
               "(ROOT (S (NP (PRP We)) (VP (VBP have) (NP (NP (DT no) (JJ useful) (NN information)) (PP (IN on) (SBAR (IN whether) (S (NP (NNS users)) (VP (VBP are) (PP (IN at) (NP (NN risk))))))))) (. .)))",
               "nsubj(have-2, We-1)\n" +
                "root(ROOT-0, have-2)\n" +
                "det(information-5, no-3)\n" +
                "amod(information-5, useful-4)\n" +
                "obj(have-2, information-5)\n" +
                "mark(are-9, on-6)\n" +
                "mark(are-9, whether-7)\n" +
                "nsubj(are-9, users-8)\n" +
                "acl(information-5, are-9)\n" +
                "case(risk-11, at-10)\n" +
                "obl(are-9, risk-11)\n"},
              {TestType.COPULA_HEAD,
               "(ROOT (S (NP (PRP I)) (VP (VBP am) (ADJP (JJ certain) (SBAR (IN that) (S (NP (PRP he)) (VP (VBD did) (NP (PRP it))))))) (. .)))",
               "nsubj(am-2, I-1)\n" +
                "root(ROOT-0, am-2)\n" +
                "xcomp(am-2, certain-3)\n" +
                "mark(did-6, that-4)\n" +
                "nsubj(did-6, he-5)\n" +
                "ccomp(certain-3, did-6)\n" +
                "obj(did-6, it-7)\n"},
              {TestType.COPULA_HEAD,
               "(ROOT (S (NP (PRP I)) (VP (VBP am) (ADJP (JJ ready) (S (VP (TO to) (VP (VB leave)))))) (. .)))",
               "nsubj(am-2, I-1)\n" +
                "root(ROOT-0, am-2)\n" +
                "xcomp(am-2, ready-3)\n" +
                "mark(leave-5, to-4)\n" +
                "xcomp(ready-3, leave-5)\n"},
              {TestType.COPULA_HEAD,
               "(ROOT (S (NP (EX There)) (VP (VBZ is) (NP (NP (DT a) (NN statue)) (PP (IN in) (NP (DT the) (NN corner))))) (. .)))",
               "expl(is-2, There-1)\n" +
                "root(ROOT-0, is-2)\n" +
                "det(statue-4, a-3)\n" +
                "nsubj(is-2, statue-4)\n" +
                "case(corner-7, in-5)\n" +
                "det(corner-7, the-6)\n" +
                "nmod(statue-4, corner-7)\n"},
              {TestType.COPULA_HEAD,
               "(ROOT (S (NP (DT The) (NN director)) (VP (VBZ is) (ADJP (NP (CD 65) (NNS years)) (JJ old))) (. .)))",
               "det(director-2, The-1)\n" +
                "nsubj(is-3, director-2)\n" +
                "root(ROOT-0, is-3)\n" +
                "nummod(years-5, 65-4)\n" +
                "obl:npmod(old-6, years-5)\n" +
                "xcomp(is-3, old-6)\n"},
              {TestType.COPULA_HEAD,
               "(ROOT (S (NP (DT The) (NN man)) (VP (VBZ is) (ADVP (RB here))) (. .)))",
               "det(man-2, The-1)\n" +
                "nsubj(is-3, man-2)\n" +
                "root(ROOT-0, is-3)\n" +
                "advmod(is-3, here-4)\n"},
              {TestType.COPULA_HEAD,
               "(ROOT (S (NP (NNP Xml) (NN field)) (VP (MD should) (VP (VB include) (NP (PDT both) (NP (DT the) (NN entity) (NN id)) (CC and) (NP (DT the) (NN entity) (NN name))) (SBAR (IN since) (S (NP (DT the) (NN entity) (NNS names)) (VP (VBP are) (RB not) (ADJP (JJ unique))))))) (. .)))",
               "compound(field-2, Xml-1)\n" +
                "nsubj(include-4, field-2)\n" +
                "aux(include-4, should-3)\n" +
                "root(ROOT-0, include-4)\n" +
                "cc:preconj(id-8, both-5)\n" +
                "det(id-8, the-6)\n" +
                "compound(id-8, entity-7)\n" +
                "obj(include-4, id-8)\n" +
                "cc(name-12, and-9)\n" +
                "det(name-12, the-10)\n" +
                "compound(name-12, entity-11)\n" +
                "conj(id-8, name-12)\n" +
                "mark(are-17, since-13)\n" +
                "det(names-16, the-14)\n" +
                "compound(names-16, entity-15)\n" +
                "nsubj(are-17, names-16)\n" +
                "advcl(include-4, are-17)\n" +
                "advmod(are-17, not-18)\n" +
                "xcomp(are-17, unique-19)\n"},
              {TestType.COPULA_HEAD,
               "(ROOT (S (S (NP (DT The) (NN government)) (VP (VBZ counts) (NP (NN money)) (SBAR (IN as) (S (NP (PRP it)) (VP (VBZ is) (VP (VBN spent))))))) (: ;) (S (NP (NNP Dodge)) (VP (VBZ counts) (NP (NNS contracts)) (SBAR (WHADVP (WRB when)) (S (NP (PRP they)) (VP (VBP are) (VP (VBN awarded))))))) (. .)))",
               "det(government-2, The-1)\n" +
                "nsubj(counts-3, government-2)\n" +
                "root(ROOT-0, counts-3)\n" +
                "obj(counts-3, money-4)\n" +
                "mark(spent-8, as-5)\n" +
                "nsubj:pass(spent-8, it-6)\n" +
                "aux:pass(spent-8, is-7)\n" +
                "advcl(counts-3, spent-8)\n" +
                "nsubj(counts-11, Dodge-10)\n" +
                "parataxis(counts-3, counts-11)\n" +
                "obj(counts-11, contracts-12)\n" +
                "advmod(awarded-16, when-13)\n" +
                "nsubj:pass(awarded-16, they-14)\n" +
                "aux:pass(awarded-16, are-15)\n" +
                "advcl(counts-11, awarded-16)\n"},

              /* Non-collapsed dependencies (with extra dependencies) */
              {TestType.NON_COLLAPSED,
               "(ROOT (S (NP (PRP I)) (VP (VBP like) (S (VP (TO to) (VP (VB swim))))) (. .)))",
               "nsubj(like-2, I-1)\n" +
                "nsubj:xsubj(swim-4, I-1)\n" +
                "root(ROOT-0, like-2)\n" +
                "mark(swim-4, to-3)\n" +
                "xcomp(like-2, swim-4)\n"},
              {TestType.NON_COLLAPSED,
               "(ROOT (S (NP (PRP He)) (VP (VBZ says) (SBAR (IN that) (S (NP (PRP you)) (VP (VBP like) (S (VP (TO to) (VP (VB swim)))))))) (. .)))",
               "nsubj(says-2, He-1)\n" +
                "root(ROOT-0, says-2)\n" +
                "mark(like-5, that-3)\n" +
                "nsubj(like-5, you-4)\n" +
                "nsubj:xsubj(swim-7, you-4)\n" +
                "ccomp(says-2, like-5)\n" +
                "mark(swim-7, to-6)\n" +
                "xcomp(like-5, swim-7)\n"},
              {TestType.NON_COLLAPSED,
               "(ROOT (S (NP (PRP I)) (VP (VBD saw) (NP (NP (DT the) (NN man)) (SBAR (WHNP (WP who)) (S (NP (PRP you)) (VP (VBP love)))))) (. .)))",
               "nsubj(saw-2, I-1)\n" +
                "root(ROOT-0, saw-2)\n" +
                "det(man-4, the-3)\n" +
                "obj(saw-2, man-4)\n" +
                "ref(man-4, who-5)\n" +
                "obj(love-7, who-5)\n" +
                "nsubj(love-7, you-6)\n" +
                "acl:relcl(man-4, love-7)\n"},
              {TestType.NON_COLLAPSED,
               "(ROOT (S (NP (PRP I)) (VP (VBD saw) (NP (NP (DT the) (NN man)) (SBAR (WHNP (WP$ whose) (NP (NN wife))) (S (NP (PRP you)) (VP (VBP love)))))) (. .)))",
               "nsubj(saw-2, I-1)\n" +
                "root(ROOT-0, saw-2)\n" +
                "det(man-4, the-3)\n" +
                "obj(saw-2, man-4)\n" +
                "ref(man-4, whose-5)\n" +
                "nmod:poss(wife-6, whose-5)\n" +
                "obj(love-8, wife-6)\n" +
                "nsubj(love-8, you-7)\n" +
                "acl:relcl(man-4, love-8)\n"},
              {TestType.NON_COLLAPSED,
               "(ROOT (S (NP (PRP I)) (VP (VBD saw) (NP (NP (DT the) (NN book)) (SBAR (WHNP (WDT which)) (S (NP (PRP you)) (VP (VBD bought)))))) (. .)))",
               "nsubj(saw-2, I-1)\n" +
                "root(ROOT-0, saw-2)\n" +
                "det(book-4, the-3)\n" +
                "obj(saw-2, book-4)\n" +
                "ref(book-4, which-5)\n" +
                "obj(bought-7, which-5)\n" +
                "nsubj(bought-7, you-6)\n" +
                "acl:relcl(book-4, bought-7)\n"},
              {TestType.NON_COLLAPSED,
               "(ROOT (SBARQ (WHNP (WP What)) (SQ (VBZ is) (NP (DT the) (NN esophagus)) (VP (VBN used) (PP (IN for)))) (. ?)))",
               "obl(used-5, What-1)\n" +
                "aux:pass(used-5, is-2)\n" +
                "det(esophagus-4, the-3)\n" +
                "nsubj:pass(used-5, esophagus-4)\n" +
                "root(ROOT-0, used-5)\n" +
                "case(What-1, for-6)\n"},
              {TestType.NON_COLLAPSED,
               "(ROOT (S (NP (PRP I)) (VP (VBD saw) (NP (NP (DT the) (NN woman)) (SBAR (WHNP (WP whom)) (S (NP (PRP you)) (VP (VBD gave) (NP (DT the) (NN package)) (PP (TO to))))))) (. .)))",
               "nsubj(saw-2, I-1)\n" +
                "root(ROOT-0, saw-2)\n" +
                "det(woman-4, the-3)\n" +
                "obj(saw-2, woman-4)\n" +
                "ref(woman-4, whom-5)\n" +
                "obl(gave-7, whom-5)\n" +
                "nsubj(gave-7, you-6)\n" +
                "acl:relcl(woman-4, gave-7)\n" +
                "det(package-9, the-8)\n" +
                "obj(gave-7, package-9)\n" +
                "case(whom-5, to-10)\n"},

             /* Test printing of extra dependencies after basic dependencies. */
             {TestType.NON_COLLAPSED_SEPARATOR,
               "(ROOT (S (NP (PRP I)) (VP (VBP like) (S (VP (TO to) (VP (VB swim))))) (. .)))",
               "nsubj(like-2, I-1)\n" +
                "root(ROOT-0, like-2)\n" +
                "mark(swim-4, to-3)\n" +
                "xcomp(like-2, swim-4)\n" +
                "======\n" +
                "nsubj:xsubj(swim-4, I-1)\n"
             },

             /* Test preposition collapsing */
             {TestType.COLLAPSED,
               "(ROOT (S (NP (NNP Lufthansa)) (VP (VBZ flies) (PP (TO to) (CC and) (IN from) (NP (NNP Serbia)))) (. .)))",
               "nsubj(flies-2, Lufthansa-1)\n" +
                "root(ROOT-0, flies-2)\n" +
                "conj:and(flies-2, flies-2')\n" +
                "case(Serbia-6, to-3)\n" +
                "cc(from-5, and-4)\n" +
                "conj:and(to-3, from-5)\n" +
                "obl:from(flies-2', Serbia-6)\n" +
                "obl:to(flies-2, Serbia-6)\n"},
             {TestType.COLLAPSED,
                "(ROOT (S (NP (NNP Lufthansa)) (VP (VBZ flies) (PP (TO to) (CC and) (IN from) (NP (NP (NNP Serbia)) (CC and) (NP (NNP France))))) (. .)))",
                "nsubj(flies-2, Lufthansa-1)\n" +
                "root(ROOT-0, flies-2)\n" +
                "conj:and(flies-2, flies-2')\n" +
                "case(Serbia-6, to-3)\n" +
                "cc(from-5, and-4)\n" +
                "conj:and(to-3, from-5)\n" +
                "obl:from(flies-2', Serbia-6)\n" +
                "obl:to(flies-2, Serbia-6)\n" +
                "cc(France-8, and-7)\n" +
                "conj:and(Serbia-6, France-8)\n"},
            {TestType.COLLAPSED,
              "(ROOT (S (NP (NNP Lufthansa)) (VP (VP (VBZ flies) (PP (IN from) (NP (NNP Serbia)))) (CC and) (VP (VBZ flies) (PP (TO to) (NP (NNP Serbia))))) (. .)))",
              "nsubj(flies-2, Lufthansa-1)\n" +
              "root(ROOT-0, flies-2)\n" +
              "case(Serbia-4, from-3)\n" +
              "obl:from(flies-2, Serbia-4)\n" +
              "cc(flies-6, and-5)\n" +
              "conj:and(flies-2, flies-6)\n" +
              "case(Serbia-8, to-7)\n" +
              "obl:to(flies-6, Serbia-8)\n"},
             {TestType.COLLAPSED,
              "(ROOT (S (NP (NNP Lufthansa)) (VP (VBZ flies) (PP (PP (IN from) (NP (NNP Serbia))) (CC and) (PP (TO to) (NP (NNP France))))) (. .)))",
              "nsubj(flies-2, Lufthansa-1)\n" +
              "root(ROOT-0, flies-2)\n" +
              "conj:and(flies-2, flies-2')\n" +
              "case(Serbia-4, from-3)\n" +
              "obl:from(flies-2, Serbia-4)\n" +
              "cc(flies-2', and-5)\n" +
              "case(France-7, to-6)\n" +
              "obl:to(flies-2', France-7)\n"},
             {TestType.COLLAPSED,
              "(ROOT (S (NP (NNP Lufthansa)) (VP (VBZ flies) (PP (PP (IN from) (NP (NNP Austria))) (, ,) (PP (TO to) (NP (NNP Syria))) (CC and) (PP (IN through) (NP (NNP Serbia))))) (. .)))",
              "nsubj(flies-2, Lufthansa-1)\n" +
              "root(ROOT-0, flies-2)\n" +
              "conj:and(flies-2, flies-2')\n" +
              "conj:and(flies-2, flies-2'')\n" +
              "case(Austria-4, from-3)\n" +
              "obl:from(flies-2, Austria-4)\n" +
              "case(Syria-7, to-6)\n" +
              "obl:to(flies-2', Syria-7)\n" +
              "cc(flies-2'', and-8)\n" +
              "case(Serbia-10, through-9)\n" +
              "obl:through(flies-2'', Serbia-10)\n"},
             {TestType.COLLAPSED,
              "(ROOT (S (NP (NNP Dole)) (VP (VBD was) (VP (VBN defeated) (PP (IN by) (NP (NNP Clinton))))) (. .)))",
              "nsubj:pass(defeated-3, Dole-1)\n" +
               "aux:pass(defeated-3, was-2)\n" +
               "root(ROOT-0, defeated-3)\n" +
               "case(Clinton-5, by-4)\n" +
               "obl:agent(defeated-3, Clinton-5)\n"},
             {TestType.COLLAPSED,
              "(ROOT (S (SBAR (IN That) (S (NP (PRP she)) (VP (VBD lied)))) (VP (VBD was) (VP (VBN suspected) (PP (IN by) (NP (NN everyone))))) (. .)))",
              "mark(lied-3, That-1)\n" +
               "nsubj(lied-3, she-2)\n" +
               "csubj:pass(suspected-5, lied-3)\n" +
               "aux:pass(suspected-5, was-4)\n" +
               "root(ROOT-0, suspected-5)\n" +
               "case(everyone-7, by-6)\n" +
               "obl:agent(suspected-5, everyone-7)\n"},
             {TestType.COLLAPSED,
              "(ROOT (S (NP (PRP I)) (VP (VBP like) (S (VP (TO to) (VP (VB swim))))) (. .)))",
              "nsubj(like-2, I-1)\n" +
               "nsubj:xsubj(swim-4, I-1)\n" +
               "root(ROOT-0, like-2)\n" +
               "mark(swim-4, to-3)\n" +
               "xcomp(like-2, swim-4)\n"},
             {TestType.COLLAPSED,
              "(ROOT (S (NP (PRP I)) (VP (VBD sat) (PP (IN on) (NP (DT the) (NN chair)))) (. .)))",
              "nsubj(sat-2, I-1)\n" +
               "root(ROOT-0, sat-2)\n" +
               "case(chair-5, on-3)\n" +
               "det(chair-5, the-4)\n" +
               "obl:on(sat-2, chair-5)\n"},
             {TestType.COLLAPSED,
              "(ROOT (S (NP (PRP We)) (VP (VBP have) (NP (NP (DT no) (JJ useful) (NN information)) (PP (IN on) (SBAR (IN whether) (S (NP (NNS users)) (VP (VBP are) (PP (IN at) (NP (NN risk))))))))) (. .)))",
              "nsubj(have-2, We-1)\n" +
               "root(ROOT-0, have-2)\n" +
               "det(information-5, no-3)\n" +
               "amod(information-5, useful-4)\n" +
               "obj(have-2, information-5)\n" +
               "mark(risk-11, on-6)\n" +
               "mark(risk-11, whether-7)\n" +
               "nsubj(risk-11, users-8)\n" +
               "cop(risk-11, are-9)\n" +
               "case(risk-11, at-10)\n" +
               "acl(information-5, risk-11)\n"},
             {TestType.COLLAPSED,
              "(ROOT (S (NP (PRP They)) (VP (VBD heard) (PP (IN about) (NP (NN asbestos))) (S (VP (VBG having) (NP (JJ questionable) (NNS properties))))) (. .)))",
              "nsubj(heard-2, They-1)\n" +
               "root(ROOT-0, heard-2)\n" +
               "case(asbestos-4, about-3)\n" +
               "obl:about(heard-2, asbestos-4)\n" +
               "xcomp(heard-2, having-5)\n" +
               "amod(properties-7, questionable-6)\n" +
               "obj(having-5, properties-7)\n"},
             {TestType.COLLAPSED,
              "(ROOT (S (NP (PRP He)) (VP (VBZ says) (SBAR (IN that) (S (NP (PRP you)) (VP (VBP like) (S (VP (TO to) (VP (VB swim)))))))) (. .)))",
              "nsubj(says-2, He-1)\n" +
               "root(ROOT-0, says-2)\n" +
               "mark(like-5, that-3)\n" +
               "nsubj(like-5, you-4)\n" +
               "nsubj:xsubj(swim-7, you-4)\n" +
               "ccomp(says-2, like-5)\n" +
               "mark(swim-7, to-6)\n" +
               "xcomp(like-5, swim-7)\n"},
             {TestType.COLLAPSED,
              "(ROOT (S (NP (NNP U.S.) (NNS forces)) (VP (VBP have) (VP (VBN been) (VP (VBN engaged) (PP (IN in) (NP (JJ intense) (NN fighting))) (SBAR (IN after) (S (NP (NNS insurgents)) (VP (VBD launched) (NP (JJ simultaneous) (NNS attacks)))))))) (. .)))",
              "compound(forces-2, U.S.-1)\n" +
               "nsubj:pass(engaged-5, forces-2)\n" +
               "aux(engaged-5, have-3)\n" +
               "aux:pass(engaged-5, been-4)\n" +
               "root(ROOT-0, engaged-5)\n" +
               "case(fighting-8, in-6)\n" +
               "amod(fighting-8, intense-7)\n" +
               "obl:in(engaged-5, fighting-8)\n" +
               "mark(launched-11, after-9)\n" +
               "nsubj(launched-11, insurgents-10)\n" +
               "advcl(engaged-5, launched-11)\n" +
               "amod(attacks-13, simultaneous-12)\n" +
               "obj(launched-11, attacks-13)\n"},
             {TestType.COLLAPSED,
              "(ROOT (S (NP (PRP I)) (VP (VBD saw) (NP (NP (DT the) (NN man)) (SBAR (WHNP (WP who)) (S (NP (PRP you)) (VP (VBP love)))))) (. .)))",
              "nsubj(saw-2, I-1)\n" +
               "root(ROOT-0, saw-2)\n" +
               "det(man-4, the-3)\n" +
               "obj(saw-2, man-4)\n" +
               "obj(love-7, man-4)\n" +
               "ref(man-4, who-5)\n" +
               "nsubj(love-7, you-6)\n" +
               "acl:relcl(man-4, love-7)\n"},
             {TestType.COLLAPSED,
              "(ROOT (S (NP (PRP I)) (VP (VBD saw) (NP (NP (DT the) (NN man)) (SBAR (WHNP (WP$ whose) (NP (NN wife))) (S (NP (PRP you)) (VP (VBP love)))))) (. .)))",
              "nsubj(saw-2, I-1)\n" +
               "root(ROOT-0, saw-2)\n" +
               "det(man-4, the-3)\n" +
               "obj(saw-2, man-4)\n" +
               "nmod:poss(wife-6, man-4)\n" +
               "ref(man-4, whose-5)\n" +
               "obj(love-8, wife-6)\n" +
               "nsubj(love-8, you-7)\n" +
               "acl:relcl(man-4, love-8)\n"},
             {TestType.COLLAPSED,
              "(ROOT (S (NP (EX There)) (VP (VBZ is) (NP (NP (DT a) (NN statue)) (PP (IN in) (NP (DT the) (NN corner))))) (. .)))",
              "expl(is-2, There-1)\n" +
               "root(ROOT-0, is-2)\n" +
               "det(statue-4, a-3)\n" +
               "nsubj(is-2, statue-4)\n" +
               "case(corner-7, in-5)\n" +
               "det(corner-7, the-6)\n" +
               "nmod:in(statue-4, corner-7)\n"},
             {TestType.COLLAPSED,
              "(ROOT (S (NP (PRP He)) (VP (VBD talked) (PP (TO to) (NP (DT the) (NN president))) (SBAR (IN in) (NN order) (S (VP (TO to) (VP (VB secure) (NP (DT the) (NN account))))))) (. .)))",
              "nsubj(talked-2, He-1)\n" +
               "root(ROOT-0, talked-2)\n" +
               "case(president-5, to-3)\n" +
               "det(president-5, the-4)\n" +
               "obl:to(talked-2, president-5)\n" +
               "mark(secure-9, in-6)\n" +
               "fixed(in-6, order-7)\n" +
               "mark(secure-9, to-8)\n" +
               "advcl(talked-2, secure-9)\n" +
               "det(account-11, the-10)\n" +
               "obj(secure-9, account-11)\n"},
             {TestType.COLLAPSED,
              "(ROOT (S (NP (PRP I)) (VP (VBD saw) (NP (NP (DT the) (NN book)) (SBAR (WHNP (WDT which)) (S (NP (PRP you)) (VP (VBD bought)))))) (. .)))",
              "nsubj(saw-2, I-1)\n" +
               "root(ROOT-0, saw-2)\n" +
               "det(book-4, the-3)\n" +
               "obj(saw-2, book-4)\n" +
               "obj(bought-7, book-4)\n" +
               "ref(book-4, which-5)\n" +
               "nsubj(bought-7, you-6)\n" +
               "acl:relcl(book-4, bought-7)\n"},
             {TestType.COLLAPSED,
              "(ROOT (S (NP (NNP Bill)) (VP (VBD picked) (NP (NP (NNP Fred)) (PP (IN for) (NP (NP (DT the) (NN team)) (VP (VBG demonstrating) (NP (PRP$ his) (NN incompetence))))))) (. .)))",
              "nsubj(picked-2, Bill-1)\n" +
               "root(ROOT-0, picked-2)\n" +
               "obj(picked-2, Fred-3)\n" +
               "case(team-6, for-4)\n" +
               "det(team-6, the-5)\n" +
               "nmod:for(Fred-3, team-6)\n" +
               "acl(team-6, demonstrating-7)\n" +
               "nmod:poss(incompetence-9, his-8)\n" +
               "obj(demonstrating-7, incompetence-9)\n"},
             {TestType.COLLAPSED,
              "(ROOT (SBARQ (WHPP (IN In) (WHNP (WDT which) (NN city))) (SQ (VBP do) (NP (PRP you)) (VP (VB live))) (. ?)))",
              "case(city-3, In-1)\n" +
               "det(city-3, which-2)\n" +
               "obl:in(live-6, city-3)\n" +
               "aux(live-6, do-4)\n" +
               "nsubj(live-6, you-5)\n" +
               "root(ROOT-0, live-6)\n"},
             {TestType.COLLAPSED,
              "(ROOT (SBARQ (WHNP (WP What)) (SQ (VBZ is) (NP (DT the) (NN esophagus)) (VP (VBN used) (PP (IN for)))) (. ?)))",
              "obl:for(used-5, What-1)\n" +
               "aux:pass(used-5, is-2)\n" +
               "det(esophagus-4, the-3)\n" +
               "nsubj:pass(used-5, esophagus-4)\n" +
               "root(ROOT-0, used-5)\n" +
               "case(What-1, for-6)\n"},
             {TestType.COLLAPSED,
              "(ROOT (S (NP (CC Both) (NP (DT the) (NNS boys)) (CC and) (NP (DT the) (NNS girls))) (VP (VBP are) (ADVP (RB here))) (. .)))",
              "cc:preconj(boys-3, Both-1)\n" +
               "det(boys-3, the-2)\n" +
               "nsubj(here-8, boys-3)\n" +
               "cc(girls-6, and-4)\n" +
               "det(girls-6, the-5)\n" +
               "conj:and(boys-3, girls-6)\n" +
               "cop(here-8, are-7)\n" +
               "root(ROOT-0, here-8)\n"},
             {TestType.COLLAPSED,
              "( (S (NP (NNP Fred)) (VP (VBD flew) (PP (IN across) (CC or) (IN across) (NP (NNP Serbia)))) (. .)))",
              "nsubj(flew-2, Fred-1)\n" +
               "root(ROOT-0, flew-2)\n" +
               "conj:or(flew-2, flew-2')\n" +
               "case(Serbia-6, across-3)\n" +
               "cc(across-5, or-4)\n" +
               "conj:or(across-3, across-5)\n" +
               "obl:across(flew-2, Serbia-6)\n" +
               "obl:across(flew-2', Serbia-6)\n"},
             {TestType.COLLAPSED,
              "(ROOT (SBARQ (WHPP (IN For) (WHNP (WRB how) (JJ long))) (SQ (VBZ is) (NP (DT an) (NN elephant)) (ADJP (JJ pregnant))) (. ?)))",
              "case(long-3, For-1)\n" +
               "advmod(long-3, how-2)\n" +
               "obl:for(pregnant-7, long-3)\n" +
               "cop(pregnant-7, is-4)\n" +
               "det(elephant-6, an-5)\n" +
               "nsubj(pregnant-7, elephant-6)\n" +
               "root(ROOT-0, pregnant-7)\n"},
             {TestType.COLLAPSED,
              "( (S (NP-SBJ-1 (PRP He)) (VP (VBD achieved) (NP (DT this)) (PP-MNR (PP (IN in) (NP (NN part))) (IN through) (NP (DT an) (JJ uncanny) (NN talent)))) (. .)))",
              "nsubj(achieved-2, He-1)\n" +
               "root(ROOT-0, achieved-2)\n" +
               "obj(achieved-2, this-3)\n" +
               "case(part-5, in-4)\n" +
               "obl:in(talent-9, part-5)\n" +
               "case(talent-9, through-6)\n" +
               "det(talent-9, an-7)\n" +
               "amod(talent-9, uncanny-8)\n" +
               "obl:through(achieved-2, talent-9)\n"},
             {TestType.COLLAPSED,
              "(ROOT (S (NP (DT The) (NN turf)) (ADVP (RB recently)) (VP (VBZ has) (VP (VBN ranged) (PP (PP (IN from) (NP (NNP Chile))) (PP (TO to) (NP (NNP Austria))) (PP (TO to) (NP (NNP Portugal)))))) (. .)))",
              "det(turf-2, The-1)\n" +
               "nsubj(ranged-5, turf-2)\n" +
               "advmod(ranged-5, recently-3)\n" +
               "aux(ranged-5, has-4)\n" +
               "root(ROOT-0, ranged-5)\n" +
               "case(Chile-7, from-6)\n" +
               "obl:from(ranged-5, Chile-7)\n" +
               "case(Austria-9, to-8)\n" +
               "obl:to(Chile-7, Austria-9)\n" +
               "case(Portugal-11, to-10)\n" +
               "obl:to(Chile-7, Portugal-11)\n"},
             {TestType.COLLAPSED,
              "( (S (CC But) (NP (NP (NNP Ms.) (NNP Poore)) (, ,) (NP (NP (DT the) (NN magazine) (POS 's)) (NN editor) (CC and) (NN publisher)) (, ,)) (VP (VBD resigned)) (. .)))",
              "cc(resigned-12, But-1)\n" +
               "compound(Poore-3, Ms.-2)\n" +
               "nsubj(resigned-12, Poore-3)\n" +
               "det(magazine-6, the-5)\n" +
               "nmod:poss(editor-8, magazine-6)\n" +
               "case(magazine-6, 's-7)\n" +
               "appos(Poore-3, editor-8)\n" +
               "cc(publisher-10, and-9)\n" +
               "conj:and(editor-8, publisher-10)\n" +
               "root(ROOT-0, resigned-12)\n"},
             {TestType.COLLAPSED,
              "( (S (NP (EX There)) (VP (VBZ 's) (ADVP (RB never)) (VP (VBN been) (NP (DT an) (NN exception)))) (. .)))",
              "expl(exception-6, There-1)\n" +
               "aux(exception-6, 's-2)\n" +
               "advmod(exception-6, never-3)\n" +
               "cop(exception-6, been-4)\n" +
               "det(exception-6, an-5)\n" +
               "root(ROOT-0, exception-6)\n"},
             {TestType.COLLAPSED,
              "( (S (NP (NNP Sotheby) (POS 's)) (PRN (, ,) (S (NP (PRP she)) (VP (VBZ says))) (, ,)) (VP (VBZ is) (VP (`` ``) (VBG wearing) (NP (DT both) (NNS hats)))) (. .) ('' '')))",
              "nsubj(wearing-9, Sotheby-1)\n" +
               "case(Sotheby-1, 's-2)\n" +
               "nsubj(says-5, she-4)\n" +
               "parataxis(wearing-9, says-5)\n" +
               "aux(wearing-9, is-7)\n" +
               "root(ROOT-0, wearing-9)\n" +
               "det(hats-11, both-10)\n" +
               "obj(wearing-9, hats-11)\n"},
             {TestType.COLLAPSED,
              "( (S (NP (NP (JJ Average) (NN maturity)) (PP (IN of) (NP (NP (NML (DT the) (NNS funds)) (POS ')) (NNS investments)))) (VP (VBD lengthened)) (. .)))",
              "amod(maturity-2, Average-1)\n" +
               "nsubj(lengthened-8, maturity-2)\n" +
               "case(investments-7, of-3)\n" +
               "det(funds-5, the-4)\n" +
               "nmod:poss(investments-7, funds-5)\n" +
               "case(funds-5, '-6)\n" +
               "nmod:of(maturity-2, investments-7)\n" +
               "root(ROOT-0, lengthened-8)\n"},


             /* Test for CC processing */
             {TestType.CC_PROCESSED,
              "(ROOT (S (NP (NNP Bill)) (VP (VBZ is) (ADJP (JJ big) (CC and) (JJ honest))) (. .)))",
              "nsubj(big-3, Bill-1)\n" +
               "nsubj(honest-5, Bill-1)\n" +
               "cop(big-3, is-2)\n" +
               "root(ROOT-0, big-3)\n" +
               "cc(honest-5, and-4)\n" +
               "conj:and(big-3, honest-5)\n"},
             {TestType.CC_PROCESSED,
              "(ROOT (S (NP (CC Both) (NP (DT the) (NNS boys)) (CC and) (NP (DT the) (NNS girls))) (VP (VBP are) (ADVP (RB here))) (. .)))",
              "cc:preconj(boys-3, Both-1)\n" +
               "det(boys-3, the-2)\n" +
               "nsubj(here-8, boys-3)\n" +
               "cc(girls-6, and-4)\n" +
               "det(girls-6, the-5)\n" +
               "conj:and(boys-3, girls-6)\n" +
               "nsubj(here-8, girls-6)\n" +
               "cop(here-8, are-7)\n" +
               "root(ROOT-0, here-8)\n"},
             {TestType.CC_PROCESSED,
              "(ROOT (S (NP-SBJ-38 (DT Neither) (NP (PRP they) ) (CC nor) (NP (NNP Mr.) (NNP McAlpine) )) (VP (MD could) (VP (VB be) (VP (VBN reached) (NP (-NONE- *-38) ) (PP-PRP (IN for) (NP (NN comment) ))))) (. .) ))",
              "cc:preconj(they-2, Neither-1)\n" +
               "nsubj:pass(reached-8, they-2)\n" +
               "cc(McAlpine-5, nor-3)\n" +
               "compound(McAlpine-5, Mr.-4)\n" +
               "conj:nor(they-2, McAlpine-5)\n" +
               "nsubj:pass(reached-8, McAlpine-5)\n" +
               "aux(reached-8, could-6)\n" +
               "aux:pass(reached-8, be-7)\n" +
               "root(ROOT-0, reached-8)\n" +
               "case(comment-10, for-9)\n" +
               "obl:for(reached-8, comment-10)\n"},
             {TestType.CC_PROCESSED,
              "(ROOT (S (NP (NNP John)) (VP (VBZ works) (PP (DT both) (PP (IN in) (NP (NNP Zurich))) (CC and) (PP (IN in) (NP (NNP London))))) (. .)))",
              "nsubj(works-2, John-1)\n" +
               "nsubj(works-2', John-1)\n" +
               "root(ROOT-0, works-2)\n" +
               "conj:and(works-2, works-2')\n" +
               "cc:preconj(Zurich-5, both-3)\n" +
               "case(Zurich-5, in-4)\n" +
               "obl:in(works-2, Zurich-5)\n" +
               "cc(works-2', and-6)\n" +
               "case(London-8, in-7)\n" +
               "obl:in(works-2', London-8)\n"},
             {TestType.CC_PROCESSED,
              "(ROOT (S (NP (NP (NNS Languages)) (PP (PP (IN with) (NP (NNS alphabets))) (CC and) (PP (IN without) (NP (NNS alphabets))))) (VP (VBP are) (ADJP (JJ difficult))) (. .)))",
              "conj:and(Languages-1, Languages-1')\n" +
               "nsubj(difficult-8, Languages-1)\n" +
               "nsubj(difficult-8, Languages-1')\n" +
               "case(alphabets-3, with-2)\n" +
               "nmod:with(Languages-1, alphabets-3)\n" +
               "cc(Languages-1', and-4)\n" +
               "case(alphabets-6, without-5)\n" +
               "nmod:without(Languages-1', alphabets-6)\n" +
               "cop(difficult-8, are-7)\n" +
               "root(ROOT-0, difficult-8)\n"},
             {TestType.CC_PROCESSED,
              "(ROOT (S (NP (PRP$ His) (NN term)) (VP (VP (VBZ has) (VP (VBN produced) (NP (NP (DT no) (JJ spectacular) (NNS failures)) (PP (PP (IN in) (NP (NNS politics))) (, ,) (PP (IN in) (NP (DT the) (NN economy))) (CC or) (PP (IN on) (NP (DT the) (JJ military) (NN front))))))) (, ,) (CC and) (VP (VBZ has) (VP (VBN chalked) (PRT (RP up)) (NP (DT some) (NNS successes))))) (. .)))",
              "nmod:poss(term-2, His-1)\n" +
               "nsubj(produced-4, term-2)\n" +
               "nsubj(chalked-22, term-2)\n" +
               "aux(produced-4, has-3)\n" +
               "root(ROOT-0, produced-4)\n" +
               "det(failures-7, no-5)\n" +
               "amod(failures-7, spectacular-6)\n" +
               "obj(produced-4, failures-7)\n" +
               "obj(produced-4, failures-7')\n" +
               "obj(produced-4, failures-7'')\n" +
               "conj:or(failures-7, failures-7')\n" +
               "conj:or(failures-7, failures-7'')\n" +
               "case(politics-9, in-8)\n" +
               "nmod:in(failures-7, politics-9)\n" +
               "case(economy-13, in-11)\n" +
               "det(economy-13, the-12)\n" +
               "nmod:in(failures-7', economy-13)\n" +
               "cc(failures-7'', or-14)\n" +
               "case(front-18, on-15)\n" +
               "det(front-18, the-16)\n" +
               "amod(front-18, military-17)\n" +
               "nmod:on(failures-7'', front-18)\n" +
               "cc(chalked-22, and-20)\n" +
               "aux(chalked-22, has-21)\n" +
               "conj:and(produced-4, chalked-22)\n" +
               "compound:prt(chalked-22, up-23)\n" +
               "det(successes-25, some-24)\n" +
               "obj(chalked-22, successes-25)\n"},
             {TestType.CC_PROCESSED,
              "(ROOT (S (NP (NNP Fred)) (VP (VBD walked) (PP (PP (IN out) (NP (DT the) (NN door))) (CC and) (PP (RB right) (IN into) (NP (DT a) (NN trap))))) (. .)))",
              "nsubj(walked-2, Fred-1)\n" +
               "nsubj(walked-2', Fred-1)\n" +
               "root(ROOT-0, walked-2)\n" +
               "conj:and(walked-2, walked-2')\n" +
               "case(door-5, out-3)\n" +
               "det(door-5, the-4)\n" +
               "obl:out(walked-2, door-5)\n" +
               "cc(walked-2', and-6)\n" +
               "advmod(trap-10, right-7)\n" +
               "case(trap-10, into-8)\n" +
               "det(trap-10, a-9)\n" +
               "obl:into(walked-2', trap-10)\n"},
             {TestType.CC_PROCESSED,
              "(ROOT (S (NP (NNP Fred)) (VP (VBD walked) (PP (PP (IN into) (NP (DT the) (NN house))) (CC and) (PP (RB right) (IN into) (NP (DT a) (NN trap))))) (. .)))",
              "nsubj(walked-2, Fred-1)\n" +
               "nsubj(walked-2', Fred-1)\n" +
               "root(ROOT-0, walked-2)\n" +
               "conj:and(walked-2, walked-2')\n" +
               "case(house-5, into-3)\n" +
               "det(house-5, the-4)\n" +
               "obl:into(walked-2, house-5)\n" +
               "cc(walked-2', and-6)\n" +
               "advmod(trap-10, right-7)\n" +
               "case(trap-10, into-8)\n" +
               "det(trap-10, a-9)\n" +
               "obl:into(walked-2', trap-10)\n"},
             {TestType.CC_PROCESSED,
              "(ROOT (S (NP (NNP Marie) (CC and) (NNP Chris)) (VP (VP (VBD went) (PRT (RP out))) (, ,) (VP (VBD drank) (NP (NN coffee))) (, ,) (CC and) (VP (VBD talked) (PP (IN about) (NP (NNP Stanford) (NNPS Dependencies))))) (. .)))",
              "nsubj(went-4, Marie-1)\n" +
               "nsubj(drank-7, Marie-1)\n" +
               "nsubj(talked-11, Marie-1)\n" +
               "cc(Chris-3, and-2)\n" +
               "conj:and(Marie-1, Chris-3)\n" +
               "nsubj(went-4, Chris-3)\n" +
               "root(ROOT-0, went-4)\n" +
               "compound:prt(went-4, out-5)\n" +
               "conj:and(went-4, drank-7)\n" +
               "obj(drank-7, coffee-8)\n" +
               "cc(talked-11, and-10)\n" +
               "conj:and(went-4, talked-11)\n" +
               "case(Dependencies-14, about-12)\n" +
               "compound(Dependencies-14, Stanford-13)\n" +
               "obl:about(talked-11, Dependencies-14)\n"},
//             {TestType.CC_PROCESSED,
//              "(ROOT (S (NP-TMP (DT These) (NNS days)) (NP (PRP he)) (VP (VBZ hustles) (PP (TO to) (NP (JJ house-painting) (NNS jobs))) (PP (IN in) (NP (PRP$ his) (NNP Chevy) (NN pickup))) (PP (IN before) (CC and) (IN after) (S (VP (NN training) (PP (IN with) (NP (DT the) (NNPS Tropics))))))) (. .)))",
//              "det(days-2, These-1)\n" +
//               "nmod:tmod(hustles-4, days-2)\n" +
//               "nsubj(hustles-4, he-3)\n" +
//               "nsubj(hustles-4', he-3)\n" +
//               "root(ROOT-0, hustles-4)\n" +
//               "conj:and(hustles-4, hustles-4')\n" +
//               "case(jobs-7, to-5)\n" +
//               "amod(jobs-7, house-painting-6)\n" +
//               "nmod:to(hustles-4, jobs-7)\n" +
//               "case(pickup-11, in-8)\n" +
//               "nmod:poss(pickup-11, his-9)\n" +
//               "compound(pickup-11, Chevy-10)\n" +
//               "nmod:in(hustles-4, pickup-11)\n" +
//               "case(training-15, before-12)\n" +
//               "cc(before-12, and-13)\n" +
//               "conj:and(before-12, after-14)\n" +
//               "advcl:after(hustles-4', training-15)\n" +
//               "advcl:before(hustles-4, training-15)\n" +
//               "case(Tropics-18, with-16)\n" +
//               "det(Tropics-18, the-17)\n" +
//               "nmod:with(training-15, Tropics-18)\n"},
             {TestType.CC_PROCESSED,
              "(ROOT (S (NP (NNP Jill)) (VP (VBD walked) (PP (PP (IN out) (NP (DT the) (NN door))) (, ,) (PP (IN over) (NP (DT the) (NN road))) (, ,) (PP (IN across) (NP (DT the) (JJ deserted) (NN block))) (, ,) (PP (IN around) (NP (DT the) (NN corner))) (, ,) (CC and) (PP (IN through) (NP (DT the) (NN park))))) (. .)))",
              "nsubj(walked-2, Jill-1)\n" +
               "nsubj(walked-2', Jill-1)\n" +
               "nsubj(walked-2'', Jill-1)\n" +
               "nsubj(walked-2''', Jill-1)\n" +
               "nsubj(walked-2'''', Jill-1)\n" +
               "root(ROOT-0, walked-2)\n" +
               "conj:and(walked-2, walked-2')\n" +
               "conj:and(walked-2, walked-2'')\n" +
               "conj:and(walked-2, walked-2''')\n" +
               "conj:and(walked-2, walked-2'''')\n" +
               "case(door-5, out-3)\n" +
               "det(door-5, the-4)\n" +
               "obl:out(walked-2, door-5)\n" +
               "case(road-9, over-7)\n" +
               "det(road-9, the-8)\n" +
               "obl:over(walked-2', road-9)\n" +
               "case(block-14, across-11)\n" +
               "det(block-14, the-12)\n" +
               "amod(block-14, deserted-13)\n" +
               "obl:across(walked-2'', block-14)\n" +
               "case(corner-18, around-16)\n" +
               "det(corner-18, the-17)\n" +
               "obl:around(walked-2''', corner-18)\n" +
               "cc(walked-2'''', and-20)\n" +
               "case(park-23, through-21)\n" +
               "det(park-23, the-22)\n" +
               "obl:through(walked-2'''', park-23)\n"},
             {TestType.CC_PROCESSED,
              "(ROOT (S (NP (NNP John)) (VP (VP (VBD noticed) (NP (DT a) (NN cockroach))) (CC and) (VP (VBD departed))) (. .)))",
              "nsubj(noticed-2, John-1)\n" +
               "nsubj(departed-6, John-1)\n" +
               "root(ROOT-0, noticed-2)\n" +
               "det(cockroach-4, a-3)\n" +
               "obj(noticed-2, cockroach-4)\n" +
               "cc(departed-6, and-5)\n" +
               "conj:and(noticed-2, departed-6)\n"},
             {TestType.CC_PROCESSED,
              "( (S (S (NP (RBR More) (JJ common) (NN chrysotile) (NNS fibers)) (VP (VP (VBP are) (ADJP (JJ curly))) (CC and) (VP (VBP are) (VP (ADVP (RBR more) (RB easily)) (VBN rejected) (PP (IN by) (NP (DT the) (NN body))))))) (, ,) (NP (NNP Dr.) (NNP Mossman)) (VP (VBD explained)) (. .)))",
              "advmod(fibers-4, More-1)\n" +
               "amod(fibers-4, common-2)\n" +
               "compound(fibers-4, chrysotile-3)\n" +
               "nsubj(curly-6, fibers-4)\n" +
               "nsubj:pass(rejected-11, fibers-4)\n" +
               "cop(curly-6, are-5)\n" +
               "ccomp(explained-18, curly-6)\n" +
               "cc(rejected-11, and-7)\n" +
               "aux:pass(rejected-11, are-8)\n" +
               "advmod(easily-10, more-9)\n" +
               "advmod(rejected-11, easily-10)\n" +
               "conj:and(curly-6, rejected-11)\n" +
               "ccomp(explained-18, rejected-11)\n" +
               "case(body-14, by-12)\n" +
               "det(body-14, the-13)\n" +
               "obl:agent(rejected-11, body-14)\n" +
               "compound(Mossman-17, Dr.-16)\n" +
               "nsubj(explained-18, Mossman-17)\n" +
               "root(ROOT-0, explained-18)\n"},
             {TestType.CC_PROCESSED,
              "( (S (NP (NNP John)) (VP (VP (VBD is) (VP (VBN appalled))) (CC and) (VP (MD will) (VP (VB complain)))) (. .)))",
              "nsubj:pass(appalled-3, John-1)\n" +
               "nsubj(complain-6, John-1)\n" +
               "aux:pass(appalled-3, is-2)\n" +
               "root(ROOT-0, appalled-3)\n" +
               "cc(complain-6, and-4)\n" +
               "aux(complain-6, will-5)\n" +
               "conj:and(appalled-3, complain-6)\n"},
             {TestType.CC_PROCESSED,
              "( (SBARQ (WHNP (WP What)) (SQ (VP (VBP are) (NP (NP (NP (NP (NNP Christopher) (NNP Marlowe) (POS 's)) (CC and) (NP (NNP Shakespeare) (POS 's))) (JJ literary) (NNS contributions)) (PP (TO to) (NP (JJ English) (NN literature)))))) (. ?)))",
              "nsubj(contributions-10, What-1)\n" +
               "cop(contributions-10, are-2)\n" +
               "compound(Marlowe-4, Christopher-3)\n" +
               "nmod:poss(contributions-10, Marlowe-4)\n" +
               "case(Marlowe-4, 's-5)\n" +
               "cc(Shakespeare-7, and-6)\n" +
               "conj:and(Marlowe-4, Shakespeare-7)\n" +
               "nmod:poss(contributions-10, Shakespeare-7)\n" +
               "case(Shakespeare-7, 's-8)\n" +
               "amod(contributions-10, literary-9)\n" +
               "root(ROOT-0, contributions-10)\n" +
               "case(literature-13, to-11)\n" +
               "amod(literature-13, English-12)\n" +
               "nmod:to(contributions-10, literature-13)\n"},
             {TestType.CC_PROCESSED,
              "( (SBARQ (WHNP (WP What)) (SQ (VP (VBP are) (NP (NP (NP (NP (NP (NNP Christopher) (NNP Marlowe)) (CC and) (NP (NNP Shakespeare))) (POS 's)) (JJ literary) (NNS contributions)) (PP (TO to) (NP (JJ English) (NN literature)))))) (. ?)))",
              "nsubj(contributions-9, What-1)\n" +
               "cop(contributions-9, are-2)\n" +
               "compound(Marlowe-4, Christopher-3)\n" +
               "nmod:poss(contributions-9, Marlowe-4)\n" +
               "cc(Shakespeare-6, and-5)\n" +
               "conj:and(Marlowe-4, Shakespeare-6)\n" +
               "nmod:poss(contributions-9, Shakespeare-6)\n" +
               "case(Marlowe-4, 's-7)\n" +
               "amod(contributions-9, literary-8)\n" +
               "root(ROOT-0, contributions-9)\n" +
               "case(literature-12, to-10)\n" +
               "amod(literature-12, English-11)\n" +
               "nmod:to(contributions-9, literature-12)\n"},
             {TestType.CC_PROCESSED,
              "( (S (NP (PRP I)) (VP (VBP like) (NP (NP (NNS dogs)) (CONJP (RB as) (RB well) (IN as)) (NP (NNS cats)))) (. .)))",
              "nsubj(like-2, I-1)\n" +
               "root(ROOT-0, like-2)\n" +
               "obj(like-2, dogs-3)\n" +
               "cc(cats-7, as-4)\n" +
               "fixed(as-4, well-5)\n" +
               "fixed(as-4, as-6)\n" +
               "obj(like-2, cats-7)\n" +
               "conj:and(dogs-3, cats-7)\n"},
             {TestType.CC_PROCESSED,
              "( (S (NP (PRP I)) (VP (VBP like) (NP (NP (NNS dogs)) (CONJP (RB rather) (IN than)) (NP (NNS cats)))) (. .)))",
              "nsubj(like-2, I-1)\n" +
               "root(ROOT-0, like-2)\n" +
               "obj(like-2, dogs-3)\n" +
               "cc(cats-6, rather-4)\n" +
               "fixed(rather-4, than-5)\n" +
               "obj(like-2, cats-6)\n" +
               "conj:negcc(dogs-3, cats-6)\n"},
             {TestType.CC_PROCESSED,
              "( (S (NP (PRP I)) (VP (VBP like) (NP (NP (NN brandy)) (CONJP (RB not) (TO to) (VB mention)) (NP (NN cognac)))) (. .)))",
              "nsubj(like-2, I-1)\n" +
               "root(ROOT-0, like-2)\n" +
               "obj(like-2, brandy-3)\n" +
               "cc(cognac-7, not-4)\n" +
               "fixed(not-4, to-5)\n" +
               "fixed(not-4, mention-6)\n" +
               "obj(like-2, cognac-7)\n" +
               "conj:and(brandy-3, cognac-7)\n"},
             {TestType.CC_PROCESSED,
              "( (S (NP (PRP I)) (VP (VBP like) (NP (CONJP (RB not) (RB only)) (NP (NNS cats)) (CONJP (CC but) (RB also)) (NP (NN dogs)))) (. .)))",
              "nsubj(like-2, I-1)\n" +
               "root(ROOT-0, like-2)\n" +
               "advmod(cats-5, not-3)\n" +
               "advmod(cats-5, only-4)\n" +
               "obj(like-2, cats-5)\n" +
               "cc(dogs-8, but-6)\n" +
               "advmod(dogs-8, also-7)\n" +
               "obj(like-2, dogs-8)\n" +
               "conj:and(cats-5, dogs-8)\n"},
             {TestType.CC_PROCESSED,
              "((S (NP (NNP Fred)) (VP (VBD flew) (PP (CONJP (RB not) (JJ only)) (PP (TO to) (NP (NNP Greece))) (CONJP (CC but) (RB also)) (PP (TO to) (NP (NNP Serbia))))) (. .)))",
              "nsubj(flew-2, Fred-1)\n" +
               "nsubj(flew-2', Fred-1)\n" +
               "root(ROOT-0, flew-2)\n" +
               "conj:and(flew-2, flew-2')\n" +
               "advmod(Greece-6, not-3)\n" +
               "advmod(Greece-6, only-4)\n" +
               "case(Greece-6, to-5)\n" +
               "obl:to(flew-2, Greece-6)\n" +
               "cc(flew-2', but-7)\n" +
               "advmod(Serbia-10, also-8)\n" +
               "case(Serbia-10, to-9)\n" +
               "obl:to(flew-2', Serbia-10)\n"},
             {TestType.CC_PROCESSED,
              "( (SINV (ADVP-TMP (RB Only) (RB recently)) (SINV (VBZ has) (NP (PRP it)) (VP (VBN been) (VP (ADVP-MNR (RB attractively)) (VBN redesigned)))) (CC and) (SINV (NP (PRP$ its) (JJ editorial) (NN product)) (VP (VBN improved))) (. .)))",
              "advmod(recently-2, Only-1)\n" +
               "advmod(redesigned-7, recently-2)\n" +
               "aux(redesigned-7, has-3)\n" +
               "nsubj:pass(redesigned-7, it-4)\n" +
               "aux:pass(redesigned-7, been-5)\n" +
               "advmod(redesigned-7, attractively-6)\n" +
               "root(ROOT-0, redesigned-7)\n" +
               "cc(improved-12, and-8)\n" +
               "nmod:poss(product-11, its-9)\n" +
               "amod(product-11, editorial-10)\n" +
               "nsubj(improved-12, product-11)\n" +
               "conj:and(redesigned-7, improved-12)\n"},
             {TestType.CC_PROCESSED,
              "( (S (NP-SBJ (JJP (JJ Political) (CC and) (NN currency)) (NNS gyrations)) (VP (MD can) (VP (VB whipsaw) (NP (DT the) (NNS funds)))) (. .)))",
              "amod(gyrations-4, Political-1)\n" +
               "cc(currency-3, and-2)\n" +
               "conj:and(Political-1, currency-3)\n" +
               "compound(gyrations-4, currency-3)\n" +
               "nsubj(whipsaw-6, gyrations-4)\n" +
               "aux(whipsaw-6, can-5)\n" +
               "root(ROOT-0, whipsaw-6)\n" +
               "det(funds-8, the-7)\n" +
               "obj(whipsaw-6, funds-8)\n"},
             {TestType.CC_PROCESSED,
              "(NP-SBJ (NNS Managers) (CC and) (NNS presenters))",
              "root(ROOT-0, Managers-1)\n" +
               "cc(presenters-3, and-2)\n" +
               "conj:and(Managers-1, presenters-3)\n"},
             {TestType.CC_PROCESSED,
              "(NP (NN education) (, ,) (NN science) (CC and) (NN culture))",
              "root(ROOT-0, education-1)\n" +
               "conj:and(education-1, science-3)\n" +
               "cc(culture-5, and-4)\n" +
               "conj:and(education-1, culture-5)\n"},
             {TestType.CC_PROCESSED,
              "(NP (NN education) (, ,) (NN science) (, ,) (CC and) (NN culture))",
              "root(ROOT-0, education-1)\n" +
                "conj:and(education-1, science-3)\n" +
                "cc(culture-6, and-5)\n" +
                "conj:and(education-1, culture-6)\n"},
             {TestType.CC_PROCESSED,
              "(NP (NNP Digital) (, ,) (NNP Hewlett) (CC and) (NNP Sun) ) ",
              "root(ROOT-0, Digital-1)\n" +
               "conj:and(Digital-1, Hewlett-3)\n" +
               "cc(Sun-5, and-4)\n" +
               "conj:and(Digital-1, Sun-5)\n"},
             {TestType.CC_PROCESSED,
              "(NP (NNP Digital) (, ,) (NNP Hewlett) (, ,) (CC and) (NNP Sun))",
              "root(ROOT-0, Digital-1)\n" +
               "conj:and(Digital-1, Hewlett-3)\n" +
               "cc(Sun-6, and-5)\n" +
               "conj:and(Digital-1, Sun-6)\n"},
             {TestType.CC_PROCESSED,
              "(NP (NP (NNP Home) (NNP Depot) ) (, ,) (NP (NNP Sun) ) (, ,) (CC and) (NP (NNP Coke) ) )",
              "compound(Depot-2, Home-1)\n" +
               "root(ROOT-0, Depot-2)\n" +
               "conj:and(Depot-2, Sun-4)\n" +
               "cc(Coke-7, and-6)\n" +
               "conj:and(Depot-2, Coke-7)\n"},
             {TestType.CC_PROCESSED,
              "(NP (NP (NNP Home) (NNP Depot) ) (, ,) (NP (NNP Sun) ) (CC and)  (NP (NNP Coke) ) )",
              "compound(Depot-2, Home-1)\n" +
               "root(ROOT-0, Depot-2)\n" +
               "conj:and(Depot-2, Sun-4)\n" +
               "cc(Coke-6, and-5)\n" +
               "conj:and(Depot-2, Coke-6)\n"},
             {TestType.CC_PROCESSED,
              "(S (NP (NP (NN Activation)) (PP (IN of) (NP (NP (NN Akt)) (, ,) (NP (NN NFkappaB)) (, ,) (CC and) (NP (NN Stat3)) (CONJP (CC but) (RB not)) (NP (NN MAPK) (NNS pathways))))) (VP (VBP are) (NP (NP (NNS characteristics)) (VP (VBN associated) (PP (IN with) (NP (NP (JJ malignant) (NN transformation)) ))))))",
              "nsubj(characteristics-14, Activation-1)\n" +
               "case(Akt-3, of-2)\n" +
               "nmod:of(Activation-1, Akt-3)\n" +
               "nmod:of(Activation-1, NFkappaB-5)\n" +
               "conj:and(Akt-3, NFkappaB-5)\n" +
               "cc(Stat3-8, and-7)\n" +
               "nmod:of(Activation-1, Stat3-8)\n" +
               "conj:and(Akt-3, Stat3-8)\n" +
               "cc(not-10, but-9)\n" +
               "cc(pathways-12, not-10)\n" +
               "compound(pathways-12, MAPK-11)\n" +
               "nmod:of(Activation-1, pathways-12)\n" +
               "conj:negcc(Akt-3, pathways-12)\n" +
               "cop(characteristics-14, are-13)\n" +
               "root(ROOT-0, characteristics-14)\n" +
               "acl(characteristics-14, associated-15)\n" +
               "case(transformation-18, with-16)\n" +
               "amod(transformation-18, malignant-17)\n" +
               "obl:with(associated-15, transformation-18)\n"},
             {TestType.COLLAPSED,
              "(ROOT (S (NP (NNP Bill)) (VP (VBD went) (PP (PP (IN over) (NP (DT the) (NN river))) (CC and) (PP (IN through) (NP (DT the) (NNS woods))))) (. .)))",
              "nsubj(went-2, Bill-1)\n" +
               "root(ROOT-0, went-2)\n" +
               "conj:and(went-2, went-2')\n" +
               "case(river-5, over-3)\n" +
               "det(river-5, the-4)\n" +
               "obl:over(went-2, river-5)\n" +
               "cc(went-2', and-6)\n" +
               "case(woods-9, through-7)\n" +
               "det(woods-9, the-8)\n" +
               "obl:through(went-2', woods-9)\n"},
             {TestType.CC_PROCESSED,
              "(ROOT (S (NP (NNP Lufthansa)) (VP (VBZ flies) (PP (TO to) (CC and) (IN from) (NP (NP (NNP Serbia)) (CC and) (NP (NNP France))))) (. .)))",
              "nsubj(flies-2, Lufthansa-1)\n" +
              "nsubj(flies-2', Lufthansa-1)\n" +
              "root(ROOT-0, flies-2)\n" +
              "conj:and(flies-2, flies-2')\n" +
              "case(Serbia-6, to-3)\n" +
              "cc(from-5, and-4)\n" +
              "conj:and(to-3, from-5)\n" +
              "obl:from(flies-2', Serbia-6)\n" +
              "obl:to(flies-2, Serbia-6)\n" +
              "cc(France-8, and-7)\n" +
              "obl:from(flies-2', France-8)\n" +
              "obl:to(flies-2, France-8)\n" +
              "conj:and(Serbia-6, France-8)\n"},
             {TestType.CC_PROCESSED,
              "((S (NP-SBJ (NP (DT The) (NN apartment)) (PP-LOC (IN across) (PP (IN from) (NP (PRP mine))))) (VP (VBD belonged) (PP-CLR (IN to) (NP (NP (DT a) (NN gang)) (PP (IN of) (NP (NNS bikers)))))) (. .)))",
              "det(apartment-2, The-1)\n" +
                "nsubj(belonged-6, apartment-2)\n" +
                "case(mine-5, across-3)\n" +
                "fixed(across-3, from-4)\n" +
                "nmod:across_from(apartment-2, mine-5)\n" +
                "root(ROOT-0, belonged-6)\n" +
                "case(gang-9, to-7)\n" +
                "det(gang-9, a-8)\n" +
                "obl:to(belonged-6, gang-9)\n" +
                "case(bikers-11, of-10)\n" +
                "nmod:of(gang-9, bikers-11)\n"},
             {TestType.CC_PROCESSED,
              "((S (NP-SBJ (PRP He)) (VP (VBZ is) (ADJP-PRD (JJ close) (PP (IN by) (NP (DT the ) (NN train) (NN station))))) (. .)))",
              "nsubj(station-7, He-1)\n" +
                  "cop(station-7, is-2)\n" +
                  "case(station-7, close-3)\n" +
                  "fixed(close-3, by-4)\n" +
                  "det(station-7, the-5)\n" +
                  "compound(station-7, train-6)\n" +
                  "root(ROOT-0, station-7)\n"},
              {TestType.CC_PROCESSED,
               "(ROOT (S (PP (ADVP (RB Apart)) (IN from) (NP (DT the) (NN roof))) (, ,) (NP (DT the) (NN house)) (VP (VBZ is) (PP (IN in) (NP (JJ good) (NN shape)))) (. .)))",
               "case(roof-4, Apart-1)\n" +
                   "fixed(Apart-1, from-2)\n" +
                   "det(roof-4, the-3)\n" +
                   "obl:apart_from(shape-11, roof-4)\n" +
                   "det(house-7, the-6)\n" +
                   "nsubj(shape-11, house-7)\n" +
                   "cop(shape-11, is-8)\n" +
                   "case(shape-11, in-9)\n" +
                   "amod(shape-11, good-10)\n" +
                   "root(ROOT-0, shape-11)\n"
              },
            {TestType.BASIC,
                    "( (S (NP (NNS Hippos)) (VP (VBP weigh) (NP (QP (RP up) (IN to) (CD 2,700)) (NNS kilograms))) (. .)))",
                    "nsubj(weigh-2, Hippos-1)\n" +
                            "root(ROOT-0, weigh-2)\n" +
                            "advmod(2,700-5, up-3)\n" +
                            "fixed(up-3, to-4)\n" +
                            "nummod(kilograms-6, 2,700-5)\n" +
                            "obj(weigh-2, kilograms-6)\n",
            },
            {TestType.BASIC,
                    "( (S (NP (NNS Hippos)) (VP (VBP weigh) (NP (QP (RB up) (IN to) (CD 2,700)) (NNS kilograms))) (. .)))",
                    "nsubj(weigh-2, Hippos-1)\n" +
                            "root(ROOT-0, weigh-2)\n" +
                            "advmod(2,700-5, up-3)\n" +
                            "fixed(up-3, to-4)\n" +
                            "nummod(kilograms-6, 2,700-5)\n" +
                            "obj(weigh-2, kilograms-6)\n",
            },

    });
  }



  public UniversalEnglishGrammaticalStructureTest(TestType type, String testTree, String testAnswer) {
    this.testTree = testTree;
    this.testAnswer = testAnswer;
    this.type = type;
  }

  @Test
  public void doTest() {
    switch(this.type) {
      case BASIC:
        testBasicRelation();
        break;
      case COPULA_HEAD:
        testBasicRelationWithCopulaAsHead();
        break;
      case NON_COLLAPSED:
        testNonCollapsedRelation();
        break;
      case NON_COLLAPSED_SEPARATOR:
        testNonCollapsedSeparator();
        break;
      case COLLAPSED:
        testCollapsedRelation();
        break;
      case CC_PROCESSED:
        testCCProcessedRelation();
        break;
      default:
        throw new RuntimeException("No test defined for test type " + this.type);
    }
  }

  /**
   * Tests that we can extract the basic grammatical relations correctly from
   * some hard-coded trees.
   *
   * Uses the sentence examples from the manual to at least test each relation.
   *
   */
  private void testBasicRelation() {
    TreeReaderFactory trf = new NPTmpRetainingTreeNormalizer.NPTmpAdvRetainingTreeReaderFactory();
    // specifying our own TreeReaderFactory is vital so that functional
    // categories - that is -TMP and -ADV in particular - are not stripped off
    Tree tree = Tree.valueOf(testTree, trf);
    GrammaticalStructure gs = new UniversalEnglishGrammaticalStructure(tree);

    assertEquals("Unexpected basic dependencies for tree " + testTree,
          testAnswer, GrammaticalStructureConversionUtils.dependenciesToString(gs, gs.typedDependencies(), tree, false, false, false));
  }



  /**
   * Tests that we can extract the basic grammatical relations correctly from
   * a hard-coded tree with copulae being the head.
   *
   */
  private void testBasicRelationWithCopulaAsHead() {
      TreeReaderFactory trf = new NPTmpRetainingTreeNormalizer.NPTmpAdvRetainingTreeReaderFactory();
      // specifying our own TreeReaderFactory is vital so that functional
      // categories - that is -TMP and -ADV in particular - are not stripped off
      Tree tree = Tree.valueOf(testTree, trf);

      GrammaticalStructure gs = new UniversalEnglishGrammaticalStructure(tree,
              new PennTreebankLanguagePack().punctuationWordRejectFilter(),
              new UniversalSemanticHeadFinder(false));


      assertEquals("Unexpected basic dependencies with copula as head for tree "+ testTree,
          testAnswer, GrammaticalStructureConversionUtils.dependenciesToString(gs, gs.typedDependencies(), tree, false, false, false));
  }

   /**
   * Tests that we can extract the non-collapsed grammatical relations (basic + extra)
   * correctly from a hard-coded tree.
   *
   */
   private void testNonCollapsedRelation() {
    TreeReaderFactory trf = new NPTmpRetainingTreeNormalizer.NPTmpAdvRetainingTreeReaderFactory();
    // specifying our own TreeReaderFactory is vital so that functional
    // categories - that is -TMP and -ADV in particular - are not stripped off
    Tree tree = Tree.valueOf(testTree, trf);
    GrammaticalStructure gs = new UniversalEnglishGrammaticalStructure(tree);

    assertEquals("Unexpected non-collapsed dependencies for tree "+ testTree,
        testAnswer, GrammaticalStructureConversionUtils.dependenciesToString(gs, gs.allTypedDependencies(), tree, false, false, false));
  }


  /**
   * Tests printing of the extra dependencies after the basic ones.
   *
   */
  private void testNonCollapsedSeparator() {

    TreeReaderFactory trf = new PennTreeReaderFactory();
    // specifying our own TreeReaderFactory is vital so that functional
    // categories - that is -TMP and -ADV in particular - are not stripped off
    Tree tree = Tree.valueOf(testTree, trf);
    GrammaticalStructure gs = new UniversalEnglishGrammaticalStructure(tree);

    assertEquals("Unexpected basic dependencies for tree "+testTree,
      testAnswer, GrammaticalStructureConversionUtils.dependenciesToString(gs, gs.allTypedDependencies(), tree, false, true, false));

  }


  /**
   * Tests that we can extract the collapsed grammatical relations correctly from
   * a hard-coded tree.
   *
   */
  private void testCollapsedRelation() {
    TreeReaderFactory trf = new PennTreeReaderFactory();

    // specifying our own TreeReaderFactory is vital so that functional
    // categories - that is -TMP and -ADV in particular - are not stripped off
    Tree tree = Tree.valueOf(testTree, trf);
    GrammaticalStructure gs = new UniversalEnglishGrammaticalStructure(tree);

    String depString = GrammaticalStructureConversionUtils.dependenciesToString(gs, gs.typedDependenciesCollapsed(Extras.MAXIMAL), tree, false, false, false);
    assertEquals("Unexpected collapsed dependencies for tree " + testTree,
          testAnswer, depString);
  }

  /**
   * Tests that we can extract the CCprocessed grammatical relations correctly from
   * a hard-coded tree.
   *
   */
  private void testCCProcessedRelation() {

    TreeReaderFactory trf = new PennTreeReaderFactory();

    // specifying our own TreeReaderFactory is vital so that functional
    // categories - that is -TMP and -ADV in particular - are not stripped off
    Tree tree = Tree.valueOf(testTree, trf);
    GrammaticalStructure gs = new UniversalEnglishGrammaticalStructure(tree);

    assertEquals("Unexpected CC processed dependencies for tree "+testTree,
          testAnswer, GrammaticalStructureConversionUtils.dependenciesToString(gs, gs.typedDependenciesCCprocessed(Extras.MAXIMAL), tree, false, false, false));
  }

}
