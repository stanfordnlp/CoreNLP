//'use strict';

/**
 * Draws constituency parses as trees of boxes, in svg.
 *
 * The words of a sentence are in order along the bottom, each in a column of
 * its own under its part of speech tag, and the other nodes are centered
 * above their children.  The trees are in one row, in the order of the
 * sentences, in a pane which scrolls sideways if they do not fit.
 *
 * params.selector is the element to draw in.  It needs to be visible, as
 * otherwise the browser does not measure the text.
 */
var ParseViewer = function(params) {
  this.container = document.querySelector(params.selector);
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

/** Draw the parse of each sentence, next to each other */
ParseViewer.prototype.showAnnotation = function(annotation) {
  var pane = document.createElement('div');
  pane.className = 'parse-pane';
  this.container.replaceChildren(pane);
  annotation.sentences.forEach(function(sentence) {
    if (sentence && sentence.parseTree) {
      ParseViewer.drawTree(ParseViewer.addSvg(pane, 'svg', {}), ParseViewer.makeNode(sentence.parseTree, 0));
    }
  });
};

/** Add an svg element with some attributes to the end of its parent */
ParseViewer.addSvg = function(parent, name, attributes) {
  var element = document.createElementNS('http://www.w3.org/2000/svg', name);
  ParseViewer.setAttributes(element, attributes);
  parent.appendChild(element);
  return element;
};

ParseViewer.setAttributes = function(element, attributes) {
  Object.keys(attributes).forEach(function(key) {
    element.setAttribute(key, attributes[key]);
  });
};

/**
 * Make the nodes of the drawing for a parse tree.
 * The word under a part of speech tag is drawn as a node of its own.
 *
 * The depth of a node is how far it is below the root, and the height is
 * how far it is above the lowest of its descendants.
 */
ParseViewer.makeNode = function(parseTree, depth) {
  var children;
  if (parseTree.isTerminal) {
    children = [{ label: parseTree.text, isWord: true, children: [], depth: depth + 1, height: 0 }];
  } else {
    children = (parseTree.children || []).map(function(child) { return ParseViewer.makeNode(child, depth + 1); });
  }
  var height = 0;
  children.forEach(function(child) {
    height = Math.max(height, child.height + 1);
  });
  return { label: parseTree.label, isTag: parseTree.isTerminal, children: children, depth: depth, height: height };
};

/** A node and all of its descendants, with each node before its children */
ParseViewer.allNodes = function(node) {
  var nodes = [node];
  // the list gets longer as this goes through it
  for (var i = 0; i < nodes.length; i++) {
    nodes = nodes.concat(nodes[i].children);
  }
  return nodes;
};

ParseViewer.drawTree = function(svg, tree) {
  var nodes = ParseViewer.allNodes(tree);

  // Draw the text first, as the size of the boxes depends on it.
  // The arrows go in a group before the nodes so that they are underneath
  var edgeGroup = ParseViewer.addSvg(svg, 'g', {});
  var nodeGroup = ParseViewer.addSvg(svg, 'g', {});
  var boxHeight = 0;
  nodes.forEach(function(node) {
    node.group = ParseViewer.addSvg(nodeGroup, 'g', { 'class': 'node ' + (node.isWord ? 'parse-TERMINAL' : 'parse-RULE') });
    node.box = ParseViewer.addSvg(node.group, 'rect', { rx: 5, ry: 5 });
    node.text = ParseViewer.addSvg(node.group, 'text', { 'text-anchor': 'middle' });
    node.text.textContent = node.label;
  });
  nodes.forEach(function(node) {
    node.textBox = node.text.getBBox();
    node.width = node.textBox.width + 2 * ParseViewer.PADDING;
    boxHeight = Math.max(boxHeight, node.textBox.height + 2 * ParseViewer.PADDING);
  });

  ParseViewer.layoutTree(tree, boxHeight);

  nodes.forEach(function(node) {
    // The y of a node is the top of its box, and the x is the middle
    ParseViewer.setAttributes(node.group, { transform: 'translate(' + node.x + ',' + node.y + ')' });
    ParseViewer.setAttributes(node.box, { x: -node.width / 2, width: node.width, height: boxHeight });
    ParseViewer.setAttributes(node.text, { y: (boxHeight - node.textBox.height) / 2 - node.textBox.y });
    node.children.forEach(function(child) {
      var edge = ParseViewer.addSvg(edgeGroup, 'g', { 'class': 'parse-EDGE' });
      ParseViewer.addSvg(edge, 'path', { 'class': 'parse-LINE', d: ParseViewer.linePath(node, child, boxHeight) });
      ParseViewer.addSvg(edge, 'path', { 'class': 'parse-ARROW', d: ParseViewer.arrowPath(child) });
    });
  });

  var width = tree.span + 2 * ParseViewer.MARGIN;
  var height = ParseViewer.levelTop(tree.height, boxHeight) + boxHeight + ParseViewer.MARGIN;
  ParseViewer.setAttributes(svg, { width: width, height: height });
  svg.style.width = width + 'px';
  svg.style.height = height + 'px';
};

/** The top of the boxes at some depth in the tree */
ParseViewer.levelTop = function(depth, boxHeight) {
  return ParseViewer.MARGIN + depth * (boxHeight + ParseViewer.LEVEL_GAP);
};

/**
 * Set the x and y of each node, given the width of its box.
 *
 * Each node gets a range of the drawing, node.span wide, which only it and
 * its descendants use.  That keeps the words in order, and it means that no
 * box or line can overlap one from another part of the tree.
 */
ParseViewer.layoutTree = function(tree, boxHeight) {
  var nodes = ParseViewer.allNodes(tree);
  var childrenFirst = nodes.slice().reverse();

  // A range has room for the ranges of the children and for the box itself
  childrenFirst.forEach(function(node) {
    node.childSpan = 0;
    node.children.forEach(function(child, i) {
      node.childSpan += child.span + (i > 0 ? ParseViewer.NODE_GAP : 0);
    });
    node.span = Math.max(node.width, node.childSpan);
  });

  // Divide the range of each node between its children
  tree.left = ParseViewer.MARGIN;
  nodes.forEach(function(node) {
    var left = node.left + (node.span - node.childSpan) / 2;
    node.children.forEach(function(child) {
      child.left = left;
      left += child.span + ParseViewer.NODE_GAP;
    });
  });

  // Center each box over its children, without leaving its range
  childrenFirst.forEach(function(node) {
    if (node.children.length > 0) {
      var middle = (node.children[0].x + node.children[node.children.length - 1].x) / 2;
      node.x = Math.max(node.left + node.width / 2, Math.min(node.left + node.span - node.width / 2, middle));
    } else {
      node.x = node.left + node.span / 2;
    }
    // The words are all at the bottom, with their tags just above them.
    // Those have a height of 0 and 1, and other nodes are at their usual depth
    node.y = ParseViewer.levelTop(node.isWord || node.isTag ? tree.height - node.height : node.depth, boxHeight);
  });
};

/** The line from a node to the arrow of its child.  It slants until it is over the child, then goes straight down */
ParseViewer.linePath = function(node, child, boxHeight) {
  var bottom = node.y + boxHeight;
  return 'M' + node.x + ',' + bottom +
    'L' + child.x + ',' + (bottom + ParseViewer.LEVEL_GAP / 2) +
    'L' + child.x + ',' + (child.y - ParseViewer.ARROW_LENGTH);
};

/** An arrowhead which points at the top of a node */
ParseViewer.arrowPath = function(node) {
  var top = node.y - ParseViewer.ARROW_LENGTH;
  return 'M' + (node.x - ParseViewer.ARROW_WIDTH / 2) + ',' + top +
    'L' + (node.x + ParseViewer.ARROW_WIDTH / 2) + ',' + top +
    'L' + node.x + ',' + node.y + 'Z';
};
