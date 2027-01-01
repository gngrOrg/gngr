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
package org.lobobrowser.svg;

import java.awt.Color;
import java.awt.Image;

import org.eclipse.jdt.annotation.Nullable;
import org.w3c.dom.Element;

/**
 * Thin host adapter supplying inherited CSS and DPI information to the SVG
 * engine without introducing a dependency on HTML renderer classes.
 */
public interface SvgHostContext {

  /**
   * Default standalone context suitable for isolated XML SVGs and tests.
   */
  SvgHostContext STANDALONE = new SvgHostContext() {
    @Override
    public Color getInheritedColor(final Element svgRoot) {
      return Color.BLACK;
    }

    @Override
    public @Nullable Color getDeclaredCssColor(final Element element) {
      return null;
    }

    @Override
    public double getFontSize(final Element element) {
      return 16.0;
    }

    @Override
    public double getRootFontSize() {
      return 16.0;
    }

    @Override
    public double getDevicePixelsPerCssPixel() {
      return 1.0;
    }

    @Override
    public boolean isDisplayNone(final Element element) {
      return false;
    }

    @Override
    public @Nullable Boolean isVisible(final Element element) {
      return null;
    }

    @Override
    public @Nullable Double getDeclaredOpacity(final Element element) {
      return null;
    }

    @Override
    public boolean isOverflowVisible(final Element element) {
      return false;
    }
  };

  /**
   * Returns the inherited CSS {@code color} for the {@code <svg>} root.
   */
  Color getInheritedColor(Element svgRoot);

  /**
   * Returns a non-{@code null} color only when {@code element} itself declares
   * an explicit CSS {@code color} property.
   */
  @Nullable
  Color getDeclaredCssColor(Element element);

  /**
   * Returns the element's font size in CSS pixels ({@code <= 0} falls back to
   * parent or {@code 16.0}).
   */
  double getFontSize(Element element);

  /**
   * Returns the document root font size in CSS pixels.
   */
  double getRootFontSize();

  /**
   * Returns the device-pixels-per-CSS-pixel scale factor ({@code 1.0} at 96 DPI,
   * {@code 0.75} at 72 DPI).
   */
  double getDevicePixelsPerCssPixel();

  /**
   * Returns {@code true} if CSS {@code display: none} applies to {@code element}.
   */
  boolean isDisplayNone(Element element);

  /**
   * Returns {@code Boolean.TRUE} for explicit CSS {@code visibility: visible},
   * {@code Boolean.FALSE} for {@code hidden}/{@code collapse}, or {@code null}
   * if not explicitly declared by CSS.
   */
  @Nullable
  Boolean isVisible(Element element);

  /**
   * Returns explicit CSS {@code opacity} clamped to {@code [0.0, 1.0]}, or
   * {@code null} if not explicitly declared by CSS.
   */
  @Nullable
  Double getDeclaredOpacity(Element element);

  /**
   * Returns {@code true} iff CSS {@code overflow} on {@code element} is
   * explicitly {@code visible}.
   */
  boolean isOverflowVisible(Element element);

  /**
   * Returns a cascaded CSS property value for an SVG presentation property
   * (such as {@code fill}, {@code stroke}, {@code clip-path}, or {@code mask})
   * declared on {@code element} via stylesheets or inline styles, or
   * {@code null} when absent.
   */
  default @Nullable String getDeclaredCssProperty(final Element element, final String propertyName) {
    return null;
  }

  /**
   * Returns the inherited CSS {@code font-family} for the {@code <svg>} root,
   * or {@code null} to use the engine default.
   */
  default @Nullable String getInheritedFontFamily(final Element svgRoot) {
    return null;
  }

  /**
   * Returns the inherited CSS {@code font-weight} for the {@code <svg>} root,
   * or {@code null} to use {@code "normal"}.
   */
  default @Nullable String getInheritedFontWeight(final Element svgRoot) {
    return null;
  }

  /**
   * Returns the inherited CSS {@code font-style} for the {@code <svg>} root,
   * or {@code null} to use {@code "normal"}.
   */
  default @Nullable String getInheritedFontStyle(final Element svgRoot) {
    return null;
  }

  /**
   * Resolves a decoded raster {@link Image} for an SVG {@code <image>}
   * element's {@code href} or {@code xlink:href}, or returns {@code null}
   * when unavailable, disallowed, or still loading asynchronously.
   */
  default @Nullable Image resolveImage(final Element imageElement, final String href) {
    return null;
  }
}
