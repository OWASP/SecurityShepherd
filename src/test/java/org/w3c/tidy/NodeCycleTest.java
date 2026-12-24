package org.w3c.tidy;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Unit tests for {@link Node#isAncestorOf(Node)}, the guard the #1002 fix relies on to refuse an
 * insertion that would place a node among its own descendants (a parent-chain cycle). Lives in the
 * {@code org.w3c.tidy} package so it can wire up the protected {@code parent} field directly.
 */
class NodeCycleTest {

  @Test
  void isAncestorOf_directParentIsAncestor() {
    Node root = new Node();
    Node child = new Node();
    child.parent = root;
    assertTrue(root.isAncestorOf(child));
  }

  @Test
  void isAncestorOf_grandparentIsAncestor() {
    Node root = new Node();
    Node mid = new Node();
    Node leaf = new Node();
    mid.parent = root;
    leaf.parent = mid;
    assertTrue(root.isAncestorOf(leaf));
    assertTrue(mid.isAncestorOf(leaf));
  }

  @Test
  void isAncestorOf_unrelatedNodeIsNotAncestor() {
    Node root = new Node();
    Node child = new Node();
    child.parent = root;
    Node other = new Node();
    assertFalse(other.isAncestorOf(child));
  }

  @Test
  void isAncestorOf_nodeIsNotItsOwnAncestor() {
    Node root = new Node();
    Node child = new Node();
    child.parent = root;
    assertFalse(child.isAncestorOf(child));
    assertFalse(root.isAncestorOf(root));
  }

  @Test
  void isAncestorOf_descendantIsNotAncestorOfItsParent() {
    Node root = new Node();
    Node child = new Node();
    child.parent = root;
    assertFalse(child.isAncestorOf(root));
  }

  @Test
  void isAncestorOf_nullOtherIsHandled() {
    Node root = new Node();
    assertFalse(root.isAncestorOf(null));
  }
}
