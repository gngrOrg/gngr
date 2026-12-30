/*
    GNU LESSER GENERAL PUBLIC LICENSE
    Copyright (C) 2006 The Lobo Project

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

    Contact info: lobochief@users.sourceforge.net
 */
package org.lobobrowser.html.domimpl;

import java.util.Locale;
import java.util.Set;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.UserDataHandler;

public class HTMLTitleElementImpl extends HTMLElementImpl {
  private static final Set<String> NON_HTML_TITLE_ANCESTORS = Set.of(
      "SVG", "MATH", "MATHML", "TEMPLATE", "IFRAME");

  public HTMLTitleElementImpl(final String name) {
    super(name, true);
  }

  @Override
  public Object setUserData(final String key, final Object data, final UserDataHandler handler) {
    if (org.lobobrowser.html.parser.HtmlParser.MODIFYING_KEY.equals(key) && (data == Boolean.FALSE)) {
      final Document document = this.document;
      if (document instanceof HTMLDocumentImpl) {
        final HTMLDocumentImpl htmlDoc = (HTMLDocumentImpl) document;
        if (this.isDocumentTitleElement(htmlDoc)) {
          final String title = normalizeTitle(this.getTextContent());
          htmlDoc.setTitleIfAbsent(title);
        }
      }
    }
    return super.setUserData(key, data, handler);
  }

  private boolean isDocumentTitleElement(final HTMLDocumentImpl doc) {
    final Element root = doc.getDocumentElement();
    if ((root != null) && "SVG".equalsIgnoreCase(root.getTagName())) {
      return this.getParentNode() == root;
    }
    Node current = this.getParentNode();
    while (current != null) {
      if (current == doc) {
        return true;
      }
      if (current instanceof Element) {
        final String tag = ((Element) current).getTagName();
        if (NON_HTML_TITLE_ANCESTORS.contains(tag.toUpperCase(Locale.ENGLISH))) {
          return false;
        }
      }
      current = current.getParentNode();
    }
    return false;
  }

  private static String normalizeTitle(final String raw) {
    if (raw == null) {
      return null;
    }
    final StringBuilder sb = new StringBuilder(raw.length());
    boolean inWhitespace = false;
    final int len = raw.length();
    for (int i = 0; i < len; i++) {
      final char ch = raw.charAt(i);
      if (isAsciiWhitespace(ch)) {
        if (sb.length() > 0) {
          inWhitespace = true;
        }
      } else {
        if (inWhitespace) {
          sb.append(' ');
          inWhitespace = false;
        }
        sb.append(ch);
      }
    }
    return sb.toString();
  }

  private static boolean isAsciiWhitespace(final char ch) {
    return (ch == ' ') || (ch == '\t') || (ch == '\n') || (ch == '\r') || (ch == '\f');
  }

}
