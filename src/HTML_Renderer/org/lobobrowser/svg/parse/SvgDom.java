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
package org.lobobrowser.svg.parse;

import java.util.Locale;

import org.eclipse.jdt.annotation.Nullable;
import org.w3c.dom.Element;

/**
 * Case-tolerant DOM helpers for reading SVG elements and attributes across both
 * HTML (uppercased tags, lowercased attributes) and XML (case-sensitive,
 * optionally prefixed) DOM implementations.
 */
public final class SvgDom {

  private SvgDom() {
  }

  /**
   * Returns the lowercased local tag name with any namespace prefix stripped,
   * or {@code ""} if {@code element} is {@code null}.
   */
  public static String localTagName(final @Nullable Element element) {
    if (element == null) {
      return "";
    }
    final String local = element.getLocalName();
    final String raw = (local != null && !local.isEmpty()) ? local : element.getTagName();
    if (raw == null || raw.isEmpty()) {
      return "";
    }
    final int colon = raw.indexOf(':');
    final String stripped = colon >= 0 ? raw.substring(colon + 1) : raw;
    return stripped.toLowerCase(Locale.ROOT);
  }

  /**
   * Reads an attribute by canonical camelCase name, falling back to its
   * lowercased form. Returns {@code null} when the attribute is absent (even on
   * standard W3C DOM implementations whose {@code getAttribute} returns
   * {@code ""} for missing attributes).
   */
  public static @Nullable String getAttribute(final @Nullable Element element, final String canonicalName) {
    if (element == null) {
      return null;
    }
    if (element.hasAttribute(canonicalName)) {
      return element.getAttribute(canonicalName);
    }
    final String lower = canonicalName.toLowerCase(Locale.ROOT);
    if (!lower.equals(canonicalName) && element.hasAttribute(lower)) {
      return element.getAttribute(lower);
    }
    return null;
  }

  /**
   * Reads a trimmed attribute value, returning {@code null} if absent or blank.
   */
  public static @Nullable String getNonBlankAttribute(final @Nullable Element element, final String canonicalName) {
    final String value = getAttribute(element, canonicalName);
    if (value == null) {
      return null;
    }
    final String trimmed = value.trim();
    return trimmed.isEmpty() ? null : trimmed;
  }
}
