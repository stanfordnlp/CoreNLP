//'use strict';

/**
 * Draws constituency parses as trees of boxes, using d3-hierarchy for the
 * layout and d3-selection to make the svg.
 *
 * params.selector is the element to draw in.  It needs to be visible, as
 * otherwise the browser does not measure the text.
 */
var ParseViewer = function(params) {
  this.svg = d3.select(params.selector).append('svg');
};

// Space between the text of a node and its box
ParseViewer.PADDING = 10;
// Vertical space between a box and its children
ParseViewer.LEVEL_GAP = 50;
// Smallest horizontal space between neighboring boxes
ParseViewer.NODE_GAP = 50;
// Space above and below the drawing, and on each side
ParseViewer.MARGIN_Y = 20;
ParseViewer.MARGIN_X = 10;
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
  var trees = annotation.sentences
    .filter(function(s) { return s && s.parseTree; })
    .map(function(s) { return d3.hierarchy(s.parseTree, ParseViewer.childNodes); });
  this.showTrees(trees);
};

ParseViewer.prototype.showTrees = function(trees) {
  this.svg.selectAll('*').remove();

  var nodes = [];
  trees.forEach(function(tree) {
    nodes = nodes.concat(tree.descendants());
  });
  if (nodes.length === 0) {
    return;
  }

  // Draw the text first, as the size of the boxes depends on it.
  // The arrows go in a group before the nodes so that they are underneath
  var edgeGroup = this.svg.append('g');
  var nodeElements = this.svg.append('g')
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

  // Lay out each tree, to the right of the previous one.
  // With a node width of 1, the separation is in pixels
  var layout = d3.tree()
    .nodeSize([1, boxHeight + ParseViewer.LEVEL_GAP])
    .separation(function(a, b) { return (a.width + b.width) / 2 + ParseViewer.NODE_GAP; });
  var right = ParseViewer.MARGIN_X - ParseViewer.NODE_GAP;
  var bottom = 0;
  trees.forEach(function(tree) {
    layout(tree);
    var treeNodes = tree.descendants();
    var treeLeft = Math.min.apply(null, treeNodes.map(function(d) { return d.x - d.width / 2; }));
    var offset = right + ParseViewer.NODE_GAP - treeLeft;
    treeNodes.forEach(function(d) {
      d.x += offset;
      d.y += ParseViewer.MARGIN_Y;
      right = Math.max(right, d.x + d.width / 2);
      bottom = Math.max(bottom, d.y + boxHeight);
    });
  });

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

  var width = right + ParseViewer.MARGIN_X;
  var height = bottom + ParseViewer.MARGIN_Y;
  this.svg
    .attr('width', width)
    .attr('height', height)
    .style('width', width + 'px')
    .style('height', height + 'px');
};

/** The line from the parent of a node to its arrow.  It slants until it is over the node, then goes straight down */
ParseViewer.linePath = function(node, boxHeight) {
  return 'M' + node.parent.x + ',' + (node.parent.y + boxHeight) +
    'L' + node.x + ',' + (node.y - ParseViewer.LEVEL_GAP / 2) +
    'L' + node.x + ',' + (node.y - ParseViewer.ARROW_LENGTH);
};

/** An arrowhead which points at the top of a node */
ParseViewer.arrowPath = function(node) {
  var top = node.y - ParseViewer.ARROW_LENGTH;
  return 'M' + (node.x - ParseViewer.ARROW_WIDTH / 2) + ',' + top +
    'L' + (node.x + ParseViewer.ARROW_WIDTH / 2) + ',' + top +
    'L' + node.x + ',' + node.y + 'Z';
};
