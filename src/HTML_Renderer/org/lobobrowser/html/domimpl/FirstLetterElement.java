/*
    GNU LESSER GENERAL PUBLIC LICENSE
    Copyright (C) 2026 gngrOrg

    This library is free software; you can redistribute it and/or
    modify it under the terms of the GNU Lesser General Public
    License as published by the Free Software Foundation; either
    version 2.1 of the License, or (at your option) any later version.

    This library is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
    Lesser General Public License for more details.

    You should have received a copy of the GNU Lesser General Public
    License along with this library; if not, write to the Free Software
    Foundation, Inc., 51 Franklin St, Fifth Floor, Boston, MA  02110-1301  USA
 */

package org.lobobrowser.html.domimpl;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.eclipse.jdt.annotation.NonNull;
import org.lobobrowser.html.style.ComputedJStyleProperties;
import org.lobobrowser.html.style.JStyleProperties;
import org.lobobrowser.js.HideFromJS;

import cz.vutbr.web.css.CSSFactory;
import cz.vutbr.web.css.CSSProperty;
import cz.vutbr.web.css.Declaration;
import cz.vutbr.web.css.NodeData;
import cz.vutbr.web.css.RuleSet;
import cz.vutbr.web.csskit.TermFactoryImpl;
import cz.vutbr.web.domassign.Analyzer.OrderedRule;

/**
 * Synthetic element representing the CSS 2.1 §5.12.2 {@code ::first-letter}
 * pseudo-element for layout and painting.
 */
public class FirstLetterElement extends HTMLElementImpl {

  private static final OrderedRule[] EMPTY_RULES = new OrderedRule[0];

  private static final Set<String> ALLOWED_PROPERTIES = Set.of(
      // Font properties
      "font", "font-family", "font-size", "font-style", "font-variant", "font-weight",
      // Text and line properties
      "line-height", "color", "text-decoration", "text-transform",
      "letter-spacing", "word-spacing", "vertical-align",
      // Float and clear properties
      "float", "clear",
      // Margin properties
      "margin", "margin-top", "margin-right", "margin-bottom", "margin-left",
      // Padding properties
      "padding", "padding-top", "padding-right", "padding-bottom", "padding-left",
      // Border properties
      "border",
      "border-top", "border-right", "border-bottom", "border-left",
      "border-width", "border-top-width", "border-right-width", "border-bottom-width", "border-left-width",
      "border-style", "border-top-style", "border-right-style", "border-bottom-style", "border-left-style",
      "border-color", "border-top-color", "border-right-color", "border-bottom-color", "border-left-color",
      "border-radius", "border-top-left-radius", "border-top-right-radius",
      "border-bottom-right-radius", "border-bottom-left-radius",
      // Background properties
      "background", "background-color", "background-image", "background-repeat",
      "background-position", "background-attachment", "background-size",
      "background-origin", "background-clip");

  private final NodeData nodeData;
  private JStyleProperties currentStyle;
  private final NodeImpl[] children;

  public FirstLetterElement(
      final HTMLElementImpl enclosingElement,
      final List<HTMLElementImpl> origins,
      final String text) {
    super("");
    setOwnerDocument(enclosingElement.getOwnerDocument());
    final ArrayList<HTMLElementImpl> activeOrigins = new ArrayList<>();
    final ArrayList<NodeData> activeLayers = new ArrayList<>();
    if (origins != null) {
      for (final HTMLElementImpl origin : origins) {
        final NodeData layer = origin.computeRawFirstLetterNodeData();
        if (layer != null) {
          activeOrigins.add(origin);
          activeLayers.add(layer);
        }
      }
    }
    final int count = activeOrigins.size();
    if (count == 0) {
      setParentImpl(enclosingElement);
      this.nodeData = createInheritedEmptyNodeData(enclosingElement.getResolvedNodeData());
      setLineHeightExplicitlyInherited(enclosingElement.isLineHeightExplicitlyInherited());
    } else {
      HTMLElementImpl parent = enclosingElement;
      for (int i = 0; i < count - 1; i++) {
        parent = new FirstLetterElement(parent, activeOrigins.get(i), activeLayers.get(i));
      }
      setParentImpl(parent);
      final boolean[] explicitLh = new boolean[1];
      this.nodeData = applyLayer(parent, activeOrigins.get(count - 1), activeLayers.get(count - 1), explicitLh);
      setLineHeightExplicitlyInherited(explicitLh[0]);
    }
    final TextImpl textNode = new TextImpl(text);
    textNode.setOwnerDocument(getOwnerDocument());
    textNode.setParentImpl(this);
    this.children = new NodeImpl[] { textNode };
  }

  private FirstLetterElement(
      final HTMLElementImpl parentElement,
      final HTMLElementImpl origin,
      final NodeData rawLayer) {
    super("");
    setParentImpl(parentElement);
    setOwnerDocument(parentElement.getOwnerDocument());
    final boolean[] explicitLh = new boolean[1];
    this.nodeData = applyLayer(parentElement, origin, rawLayer, explicitLh);
    setLineHeightExplicitlyInherited(explicitLh[0]);
    this.children = null;
  }

  private static NodeData createInheritedEmptyNodeData(final NodeData parentData) {
    final NodeData empty = CSSFactory.createNodeData();
    if (parentData != null) {
      empty.inheritFrom(parentData);
      empty.concretize();
    }
    HTMLElementImpl.normalizeOutlineWidth(empty);
    return empty;
  }

  private static NodeData applyLayer(
      final HTMLElementImpl parentElement,
      final HTMLElementImpl origin,
      final NodeData layer,
      final boolean[] outExplicitLineHeightInherit) {
    final NodeData parentData = parentElement.getResolvedNodeData();
    boolean explicitLh = parentElement.isLineHeightExplicitlyInherited();
    final CSSProperty.LineHeight rawLh = layer.getProperty("line-height", false);
    if (rawLh == CSSProperty.LineHeight.INHERIT || rawLh == CSSProperty.LineHeight.UNSET) {
      explicitLh = true;
    } else if (rawLh != null) {
      explicitLh = false;
    }
    final CSSProperty.Float rawFloat = layer.getProperty("float", false);
    if (rawFloat == CSSProperty.Float.INHERIT && origin != parentElement) {
      final CSSProperty.Float originFloat = origin.getResolvedNodeData().getProperty("float", true);
      if (originFloat != null) {
        final Declaration floatDecl = CSSFactory.getRuleFactory().createDeclaration();
        floatDecl.unlock();
        floatDecl.setProperty("float");
        floatDecl.add(TermFactoryImpl.getInstance().createIdent(originFloat.toString()));
        layer.push(floatDecl);
      }
    }
    layer.inheritFrom(parentData);
    layer.concretize();
    HTMLElementImpl.normalizeOutlineWidth(layer);
    if (outExplicitLineHeightInherit != null && outExplicitLineHeightInherit.length > 0) {
      outExplicitLineHeightInherit[0] = explicitLh;
    }
    return layer;
  }

  public static boolean isAllowedProperty(final String propertyName) {
    if (propertyName == null) {
      return false;
    }
    if (propertyName.startsWith("--")) {
      return true;
    }
    return ALLOWED_PROPERTIES.contains(propertyName.toLowerCase(Locale.ROOT));
  }

  static OrderedRule[] filterFirstLetterRules(final OrderedRule[] rules) {
    if (rules == null || rules.length == 0) {
      return EMPTY_RULES;
    }
    OrderedRule[] out = null;
    int count = 0;
    for (int i = 0; i < rules.length; i++) {
      final OrderedRule or = rules[i];
      final OrderedRule filtered = filterRule(or);
      if (filtered != or) {
        if (out == null) {
          out = new OrderedRule[rules.length];
          System.arraycopy(rules, 0, out, 0, i);
          count = i;
        }
        if (filtered != null) {
          out[count++] = filtered;
        }
      } else if (out != null) {
        out[count++] = or;
      } else {
        count++;
      }
    }
    if (out == null) {
      return rules;
    }
    return count == 0 ? EMPTY_RULES : Arrays.copyOf(out, count);
  }

  private static OrderedRule filterRule(final OrderedRule or) {
    final RuleSet orig = or.getRule();
    boolean hasDisallowed = false;
    for (final Declaration decl : orig) {
      if (!isAllowedProperty(decl.getProperty())) {
        hasDisallowed = true;
        break;
      }
    }
    if (!hasDisallowed) {
      return or;
    }
    final RuleSet filtered = CSSFactory.getRuleFactory().createSet();
    filtered.unlock();
    filtered.setSelectors(Arrays.asList(orig.getSelectors()));
    for (final Declaration decl : orig) {
      if (isAllowedProperty(decl.getProperty())) {
        filtered.add(decl);
      }
    }
    if (filtered.isEmpty()) {
      return null;
    }
    return new OrderedRule(filtered, or.getOrder());
  }

  public static NodeData resolveNodeData(
      final HTMLElementImpl enclosing,
      final List<HTMLElementImpl> origins,
      final boolean[] outExplicitLineHeightInherit) {
    NodeData current = enclosing.getResolvedNodeData();
    boolean explicitLh = enclosing.isLineHeightExplicitlyInherited();
    boolean appliedAny = false;
    if (origins != null) {
      for (final HTMLElementImpl origin : origins) {
        final NodeData layer = origin.computeRawFirstLetterNodeData();
        if (layer == null) {
          continue;
        }
        appliedAny = true;
        final CSSProperty.LineHeight rawLh = layer.getProperty("line-height", false);
        if (rawLh == CSSProperty.LineHeight.INHERIT || rawLh == CSSProperty.LineHeight.UNSET) {
          explicitLh = true;
        } else if (rawLh != null) {
          explicitLh = false;
        }
        final CSSProperty.Float rawFloat = layer.getProperty("float", false);
        if (rawFloat == CSSProperty.Float.INHERIT && origin != enclosing) {
          final CSSProperty.Float originFloat = origin.getResolvedNodeData().getProperty("float", true);
          if (originFloat != null) {
            final Declaration floatDecl = CSSFactory.getRuleFactory().createDeclaration();
            floatDecl.unlock();
            floatDecl.setProperty("float");
            floatDecl.add(TermFactoryImpl.getInstance().createIdent(originFloat.toString()));
            layer.push(floatDecl);
          }
        }
        layer.inheritFrom(current);
        layer.concretize();
        HTMLElementImpl.normalizeOutlineWidth(layer);
        current = layer;
      }
    }
    if (!appliedAny) {
      current = createInheritedEmptyNodeData(current);
    }
    if (outExplicitLineHeightInherit != null && outExplicitLineHeightInherit.length > 0) {
      outExplicitLineHeightInherit[0] = explicitLh;
    }
    return current;
  }

  @Override
  @HideFromJS
  public @NonNull JStyleProperties getCurrentStyle() {
    synchronized (this) {
      if (currentStyle != null) {
        return currentStyle;
      }
      currentStyle = new ComputedJStyleProperties(this, this.nodeData, true);
      return currentStyle;
    }
  }

  @Override
  @HideFromJS
  public NodeData getResolvedNodeData() {
    return this.nodeData;
  }

  @Override
  @HideFromJS
  public boolean hasFirstLetterRules() {
    return false;
  }

  @Override
  @HideFromJS
  public NodeData computeRawFirstLetterNodeData() {
    return null;
  }

  @Override
  public NodeImpl[] getChildrenArray() {
    return this.children;
  }
}
