//'use strict';

/**
 * Draws constituency parses as trees of boxes, using d3-hierarchy to
 * represent the trees and d3-selection to make the svg.
 *
 * The words of a sentence are in order along the bottom, each in a column of
 * its own under its part of speech tag, and the other nodes are centered
 * above their children.  The
 * trees are in one row, in the order of the sentences, in a pane which scrolls
 * sideways if they do not fit.
 *
 * params.selector is the element to draw in.  It needs to be visible, as
 * otherwise the browser does not measure the text.
 */
var ParseViewer = function(params) {
  this.container = d3.select(params.selector);
};

// Space between the text of a node and its box
ParseViewer.PADDING = 10;
// Vertical space between a box and its children
ParseViewer.LEVEL_GAP = 35;
// Horizontal space between neighboring columns
ParseViewer.NODE_GAP = 15;
// Space between a drawing and the edges of its pane
ParseViewer.MARGIN = 15;
ParseViewer.ARROW_LENGTH = 8;
ParseViewer.ARROW_WIDTH = 8;

/**
 * The children of a node in the drawing.
 * The word under a part of speech tag is drawn as a node of its own.
 */
ParseViewer.childNodes = function(node) {
  if (node.isTerminal) {
    return [{ label: node.text, isWord: true }];
  }
  return node.children;
};

/** Draw the parse of each sentence, next to each other */
ParseViewer.prototype.showAnnotation = function(annotation) {
  this.container.selectAll('*').remove();
  var pane = this.container.append('div').attr('class', 'parse-pane');
  annotation.sentences.forEach(function(sentence) {
    if (sentence && sentence.parseTree) {
      ParseViewer.drawTree(pane.append('svg'), d3.hierarchy(sentence.parseTree, ParseViewer.childNodes));
    }
  });
};

ParseViewer.drawTree = function(svg, tree) {
  var nodes = tree.descendants();

  // Draw the text first, as the size of the boxes depends on it.
  // The arrows go in a group before the nodes so that they are underneath
  var edgeGroup = svg.append('g');
  var nodeElements = svg.append('g')
    .selectAll('g')
    .data(nodes)
    .join('g')
    .attr('class', function(d) { return 'node ' + (d.data.isWord ? 'parse-TERMINAL' : 'parse-RULE'); });
  var boxElements = nodeElements.append('rect').attr('rx', 5).attr('ry', 5);
  var textElements = nodeElements.append('text')
    .attr('text-anchor', 'middle')
    .text(function(d) { return d.data.label; });

  var boxHeight = 0;
  textElements.each(function(d) {
    d.textBox = this.getBBox();
    d.width = d.textBox.width + 2 * ParseViewer.PADDING;
    boxHeight = Math.max(boxHeight, d.textBox.height + 2 * ParseViewer.PADDING);
  });

  ParseViewer.layoutTree(tree, boxHeight);

  // The y of a node is the top of its box, and the x is the middle
  nodeElements.attr('transform', function(d) { return 'translate(' + d.x + ',' + d.y + ')'; });
  boxElements
    .attr('x', function(d) { return -d.width / 2; })
    .attr('width', function(d) { return d.width; })
    .attr('height', boxHeight);
  textElements.attr('y', function(d) { return (boxHeight - d.textBox.height) / 2 - d.textBox.y; });

  var edges = edgeGroup.selectAll('g')
    .data(nodes.filter(function(d) { return d.parent; }))
    .join('g')
    .attr('class', 'parse-EDGE');
  edges.append('path')
    .attr('class', 'parse-LINE')
    .attr('d', function(d) { return ParseViewer.linePath(d, boxHeight); });
  edges.append('path')
    .attr('class', 'parse-ARROW')
    .attr('d', ParseViewer.arrowPath);

  var width = tree.span + 2 * ParseViewer.MARGIN;
  var height = ParseViewer.levelTop(tree.height, boxHeight) + boxHeight + ParseViewer.MARGIN;
  svg
    .attr('width', width)
    .attr('height', height)
    .style('width', width + 'px')
    .style('height', height + 'px');
};

/** The top of the boxes at some depth in the tree */
ParseViewer.levelTop = function(depth, boxHeight) {
  return ParseViewer.MARGIN + depth * (boxHeight + ParseViewer.LEVEL_GAP);
};

/**
 * Set the x and y of each node, given the width of its box.
 *
 * Each node gets a range of the drawing, d.span wide, which only it and its
 * descendants use.  That keeps the words in order, and it means that no box
 * or line can overlap one from another part of the tree.
 */
ParseViewer.layoutTree = function(tree, boxHeight) {
  // Children first: a range has room for the ranges of the children and for the box itself
  tree.eachAfter(function(d) {
    d.childSpan = 0;
    (d.children || []).forEach(function(child, i) {
      d.childSpan += child.span + (i > 0 ? ParseViewer.NODE_GAP : 0);
    });
    d.span = Math.max(d.width, d.childSpan);
  });

  // Parents first: divide the range of each node between its children
  tree.left = ParseViewer.MARGIN;
  tree.eachBefore(function(d) {
    var left = d.left + (d.span - d.childSpan) / 2;
    (d.children || []).forEach(function(child) {
      child.left = left;
      left += child.span + ParseViewer.NODE_GAP;
    });
  });

  // Children first again: center each box over its children, without leaving its range
  tree.eachAfter(function(d) {
    if (d.children) {
      var middle = (d.children[0].x + d.children[d.children.length - 1].x) / 2;
      d.x = Math.max(d.left + d.width / 2, Math.min(d.left + d.span - d.width / 2, middle));
    } else {
      d.x = d.left + d.span / 2;
    }
    // The words are all at the bottom, with their tags just above them.
    // Those have a height of 0 and 1, and other nodes are at their usual depth
    d.y = ParseViewer.levelTop(d.data.isWord || d.data.isTerminal ? tree.height - d.height : d.depth, boxHeight);
  });
};

/** The line from the parent of a node to its arrow.  It slants until it is over the node, then goes straight down */
ParseViewer.linePath = function(node, boxHeight) {
  var parentBottom = node.parent.y + boxHeight;
  return 'M' + node.parent.x + ',' + parentBottom +
    'L' + node.x + ',' + (parentBottom + ParseViewer.LEVEL_GAP / 2) +
    'L' + node.x + ',' + (node.y - ParseViewer.ARROW_LENGTH);
};

/** An arrowhead which points at the top of a node */
ParseViewer.arrowPath = function(node) {
  var top = node.y - ParseViewer.ARROW_LENGTH;
  return 'M' + (node.x - ParseViewer.ARROW_WIDTH / 2) + ',' + top +
    'L' + (node.x + ParseViewer.ARROW_WIDTH / 2) + ',' + top +
    'L' + node.x + ',' + node.y + 'Z';
};
