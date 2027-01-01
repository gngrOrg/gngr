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
package org.lobobrowser.html.domimpl;

/**
 * DOM element implementation for inline {@code <svg>} elements.
 */
public class HTMLSvgElementImpl extends HTMLAbstractUIElement {

  public HTMLSvgElementImpl(final String name) {
    super(name);
  }

  @Override
  protected void handleAttributeChanged(final String name, final String oldValue, final String newValue) {
    super.handleAttributeChanged(name, oldValue, newValue);
    if ("width".equals(name) || "height".equals(name)
        || "viewbox".equals(name) || "preserveaspectratio".equals(name)) {
      this.informSizeInvalid();
    } else if ("style".equals(name) || "fill".equals(name) || "stroke".equals(name)
        || "opacity".equals(name) || "color".equals(name) || "overflow".equals(name)
        || "display".equals(name) || "visibility".equals(name)) {
      this.informLookInvalid();
    }
  }
}
