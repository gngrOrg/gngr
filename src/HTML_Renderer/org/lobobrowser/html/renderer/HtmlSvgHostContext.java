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
package org.lobobrowser.html.renderer;

import java.awt.Color;
import java.awt.Image;
import java.util.Locale;
import java.util.Set;

import org.eclipse.jdt.annotation.Nullable;
import org.lobobrowser.html.domimpl.HTMLDocumentImpl;
import org.lobobrowser.html.domimpl.HTMLElementImpl;
import org.lobobrowser.html.style.HtmlValues;
import org.lobobrowser.html.style.RenderState;
import org.lobobrowser.svg.SvgHostContext;
import org.lobobrowser.svg.parse.SvgColorParser;
import org.lobobrowser.svg.parse.SvgLengthParser;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

/**
 * {@link SvgHostContext} bridge backed by HTML {@link RenderState} and
 * computed CSS properties.
 */
final class HtmlSvgHostContext implements SvgHostContext {

  @FunctionalInterface
  interface ImageResolver {
    @Nullable
    Image resolveImage(Element imageElement, String href);
  }

  private static final Set<String> CSS_TEXT_PROPERTIES = Set.of(
      "font-family", "font-size", "font-weight", "font-style", "letter-spacing", "text-decoration");

  private final HTMLElementImpl svgRootElement;
  private final @Nullable ImageResolver imageResolver;

  HtmlSvgHostContext(final HTMLElementImpl svgRootElement) {
    this(svgRootElement, null);
  }

  HtmlSvgHostContext(final HTMLElementImpl svgRootElement, final @Nullable ImageResolver imageResolver) {
    this.svgRootElement = svgRootElement;
    this.imageResolver = imageResolver;
  }

  @Override
  public Color getInheritedColor(final Element svgRoot) {
    if (svgRoot instanceof HTMLElementImpl el) {
      final RenderState rs = el.getRenderState();
      if (rs != null) {
        final Color color = rs.getColor();
        if (color != null) {
          return color;
        }
      }
    }
    return Color.BLACK;
  }

  @Override
  public @Nullable Color getDeclaredCssColor(final Element element) {
    if (element instanceof HTMLElementImpl el) {
      final String declared = el.getCurrentStyle().getDeclaredPropertyValue("color");
      if (declared != null) {
        final String lower = declared.toLowerCase(Locale.ROOT);
        if (!"inherit".equals(lower) && !"currentcolor".equals(lower)) {
          return SvgColorParser.parseColor(declared);
        }
      }
    }
    return null;
  }

  @Override
  public double getFontSize(final Element element) {
    if (element instanceof HTMLElementImpl el) {
      final RenderState rs = el.getRenderState();
      if (rs != null) {
        final float fs = rs.getComputedFontSize();
        if (fs > 0.0f && Float.isFinite(fs)) {
          return fs;
        }
      }
    }
    return -1.0;
  }

  @Override
  public double getRootFontSize() {
    final Document ownerDoc = this.svgRootElement.getOwnerDocument();
    if (ownerDoc instanceof HTMLDocumentImpl doc) {
      final Element docEl = doc.getDocumentElement();
      if (docEl instanceof HTMLElementImpl htmlEl) {
        final RenderState rs = htmlEl.getRenderState();
        if (rs != null) {
          final float fs = rs.getComputedFontSize();
          if (fs > 0.0f && Float.isFinite(fs)) {
            return fs;
          }
        }
      }
    }
    return HtmlValues.DEFAULT_FONT_SIZE;
  }

  @Override
  public double getDevicePixelsPerCssPixel() {
    return HtmlValues.getDevicePixelsPerCssPixel();
  }

  @Override
  public boolean isDisplayNone(final Element element) {
    if (element instanceof HTMLElementImpl el) {
      final String display = el.getCurrentStyle().getDisplay();
      return display != null && "none".equalsIgnoreCase(display.trim());
    }
    return false;
  }

  @Override
  public @Nullable Boolean isVisible(final Element element) {
    if (element instanceof HTMLElementImpl el) {
      final String declared = el.getCurrentStyle().getDeclaredPropertyValue("visibility");
      if (declared != null) {
        return switch (declared.trim().toLowerCase(Locale.ROOT)) {
          case "visible" -> Boolean.TRUE;
          case "hidden", "collapse" -> Boolean.FALSE;
          default -> null;
        };
      }
    }
    return null;
  }

  @Override
  public @Nullable Double getDeclaredOpacity(final Element element) {
    if (element instanceof HTMLElementImpl el) {
      final String declared = el.getCurrentStyle().getDeclaredPropertyValue("opacity");
      if (declared != null) {
        final double parsed = SvgLengthParser.parseOpacity(declared, Double.NaN);
        return Double.isFinite(parsed) ? parsed : null;
      }
    }
    return null;
  }

  @Override
  public boolean isOverflowVisible(final Element element) {
    if (element instanceof HTMLElementImpl el) {
      final String overflow = el.getCurrentStyle().getOverflow();
      return overflow != null && "visible".equalsIgnoreCase(overflow.trim());
    }
    return false;
  }

  @Override
  public @Nullable String getDeclaredCssProperty(final Element element, final String propertyName) {
    if (element instanceof HTMLElementImpl el) {
      final String svgVal = el.getDeclaredSvgCssProperty(propertyName);
      if (svgVal != null) {
        return svgVal;
      }
      if (CSS_TEXT_PROPERTIES.contains(propertyName)) {
        return el.getCurrentStyle().getDeclaredPropertyValue(propertyName);
      }
    }
    return null;
  }

  @Override
  public @Nullable String getInheritedFontFamily(final Element svgRoot) {
    if (svgRoot instanceof HTMLElementImpl el) {
      final String val = el.getCurrentStyle().getFontFamily();
      return (val == null || val.isBlank()) ? null : val;
    }
    return null;
  }

  @Override
  public @Nullable String getInheritedFontWeight(final Element svgRoot) {
    if (svgRoot instanceof HTMLElementImpl el) {
      final String val = el.getCurrentStyle().getFontWeight();
      return (val == null || val.isBlank()) ? null : val;
    }
    return null;
  }

  @Override
  public @Nullable String getInheritedFontStyle(final Element svgRoot) {
    if (svgRoot instanceof HTMLElementImpl el) {
      final String val = el.getCurrentStyle().getFontStyle();
      return (val == null || val.isBlank()) ? null : val;
    }
    return null;
  }

  @Override
  public @Nullable Image resolveImage(final Element imageElement, final String href) {
    return this.imageResolver == null ? null : this.imageResolver.resolveImage(imageElement, href);
  }
}
