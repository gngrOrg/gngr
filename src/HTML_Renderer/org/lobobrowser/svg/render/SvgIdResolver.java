/*
    GNU LESSER GENERAL PUBLIC LICENSE
    Copyright (C) 2027 gngrOrg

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
package org.lobobrowser.svg.render;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import org.eclipse.jdt.annotation.Nullable;
import org.lobobrowser.svg.parse.SvgDom;
import org.w3c.dom.DOMException;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

/**
 * Resolves SVG fragment references ({@code #id}, {@code url(#id)}, {@code href},
 * and {@code xlink:href}) within an {@code <svg>} root and its owning document.
 */
public final class SvgIdResolver {

  private static final String XLINK_NS = "http://www.w3.org/1999/xlink";

  private final Element svgRoot;
  private @Nullable Map<String, Element> localIndex;
  private @Nullable Map<String, Element> documentIndex;

  public SvgIdResolver(final Element svgRoot) {
    this.svgRoot = svgRoot;
  }

  /**
   * Resolves an element by its {@code id} attribute, checking the owning
   * {@code <svg>} subtree first, then the owner document.
   */
  public @Nullable Element resolveById(final @Nullable String id) {
    if (id == null || id.isBlank()) {
      return null;
    }
    final String trimmed = id.trim();
    final Map<String, Element> local = ensureLocalIndex();
    final Element foundLocal = local.get(trimmed);
    if (foundLocal != null) {
      return foundLocal;
    }

    final Document ownerDoc = this.svgRoot.getOwnerDocument();
    if (ownerDoc == null) {
      return null;
    }
    final Element byDocId = ownerDoc.getElementById(trimmed);
    if (byDocId != null) {
      return byDocId;
    }
    final Element docEl = ownerDoc.getDocumentElement();
    if (docEl != null && docEl != this.svgRoot) {
      return ensureDocumentIndex(docEl).get(trimmed);
    }
    return null;
  }

  /**
   * Resolves the target referenced by {@code href} or {@code xlink:href} on
   * {@code element}.
   */
  public @Nullable Element resolveByHref(final Element element) {
    return resolveById(extractFragmentId(getHref(element)));
  }

  /**
   * Returns the non-blank {@code href} or {@code xlink:href} value of
   * {@code element}, or {@code null} when absent.
   */
  public static @Nullable String getHref(final Element element) {
    final String href = SvgDom.getNonBlankAttribute(element, "href");
    if (href != null) {
      return href;
    }
    final String xlinkAttr = SvgDom.getNonBlankAttribute(element, "xlink:href");
    if (xlinkAttr != null) {
      return xlinkAttr;
    }
    try {
      final String xlinkNs = element.getAttributeNS(XLINK_NS, "href");
      if (xlinkNs != null) {
        final String trimmed = xlinkNs.trim();
        if (!trimmed.isEmpty()) {
          return trimmed;
        }
      }
    } catch (final DOMException ignored) {
      // Non-namespace DOM implementations (e.g. HTMLDocumentImpl) throw NOT_SUPPORTED_ERR.
    }
    return null;
  }

  /**
   * Extracts a fragment identifier from {@code #id}, {@code url(#id)},
   * {@code url('#id')}, or {@code url("#id")}.
   */
  public static @Nullable String extractFragmentId(final @Nullable String ref) {
    if (ref == null) {
      return null;
    }
    String text = ref.trim();
    if (text.isEmpty()) {
      return null;
    }
    final String lower = text.toLowerCase(Locale.ROOT);
    if (lower.startsWith("url(")) {
      final int close = text.indexOf(')');
      if (close < 0) {
        return null;
      }
      text = unquote(text.substring(4, close).trim());
    }
    final int hash = text.indexOf('#');
    if (hash < 0) {
      return null;
    }
    final String id = text.substring(hash + 1).trim();
    return id.isEmpty() ? null : id;
  }

  private Map<String, Element> ensureLocalIndex() {
    Map<String, Element> index = this.localIndex;
    if (index == null) {
      index = new HashMap<>();
      indexSubtree(this.svgRoot, index);
      this.localIndex = index;
    }
    return index;
  }

  private Map<String, Element> ensureDocumentIndex(final Element docEl) {
    Map<String, Element> index = this.documentIndex;
    if (index == null) {
      index = new HashMap<>();
      indexSubtree(docEl, index);
      this.documentIndex = index;
    }
    return index;
  }

  private static void indexSubtree(final Element root, final Map<String, Element> index) {
    final String id = SvgDom.getNonBlankAttribute(root, "id");
    if (id != null) {
      index.putIfAbsent(id, root);
    }
    for (Node child = root.getFirstChild(); child != null; child = child.getNextSibling()) {
      if (child instanceof Element childEl) {
        indexSubtree(childEl, index);
      }
    }
  }

  private static String unquote(final String value) {
    final int len = value.length();
    if (len >= 2) {
      final char first = value.charAt(0);
      final char last = value.charAt(len - 1);
      if ((first == '\'' && last == '\'') || (first == '"' && last == '"')) {
        return value.substring(1, len - 1).trim();
      }
    }
    return value;
  }
}
