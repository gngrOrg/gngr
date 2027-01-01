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

import java.awt.Graphics2D;

import org.eclipse.jdt.annotation.Nullable;
import org.lobobrowser.svg.render.SvgHitTester;
import org.lobobrowser.svg.render.SvgPainter;
import org.w3c.dom.Element;

/**
 * Public entry point for measuring and painting inline SVG DOM subtrees.
 */
public final class SvgRenderer {

  private SvgRenderer() {
  }

  /**
   * Measures intrinsic dimensions, {@code viewBox}, and aspect ratio of
   * {@code svgRoot}.
   */
  public static SvgSizing.IntrinsicMetrics measure(final Element svgRoot, final SvgHostContext host) {
    return SvgSizing.measure(svgRoot, host);
  }

  /**
   * Paints {@code svgRoot} into the given device-pixel viewport using
   * {@code host} for CSS/DPI context.
   */
  public static void paint(
      final Element svgRoot,
      final Graphics2D g,
      final double viewportWidthDevicePx,
      final double viewportHeightDevicePx,
      final SvgHostContext host) {
    SvgPainter.paintRoot(svgRoot, g, viewportWidthDevicePx, viewportHeightDevicePx, host);
  }

  /**
   * Paints {@code svgRoot} using {@link SvgHostContext#STANDALONE}.
   */
  public static void paint(
      final Element svgRoot,
      final Graphics2D g,
      final double viewportWidthDevicePx,
      final double viewportHeightDevicePx) {
    SvgPainter.paintRoot(svgRoot, g, viewportWidthDevicePx, viewportHeightDevicePx, SvgHostContext.STANDALONE);
  }

  /**
   * Returns the topmost hit element within {@code svgRoot} at the given
   * device-pixel viewport coordinate, or {@code null} when nothing matches.
   */
  public static @Nullable Element hitTest(
      final Element svgRoot,
      final double viewportWidthDevicePx,
      final double viewportHeightDevicePx,
      final double pointXDevicePx,
      final double pointYDevicePx,
      final SvgHostContext host) {
    return SvgHitTester.hitTestRoot(
        svgRoot, viewportWidthDevicePx, viewportHeightDevicePx, pointXDevicePx, pointYDevicePx, host);
  }

  /**
   * Hit-tests {@code svgRoot} using {@link SvgHostContext#STANDALONE}.
   */
  public static @Nullable Element hitTest(
      final Element svgRoot,
      final double viewportWidthDevicePx,
      final double viewportHeightDevicePx,
      final double pointXDevicePx,
      final double pointYDevicePx) {
    return SvgHitTester.hitTestRoot(
        svgRoot, viewportWidthDevicePx, viewportHeightDevicePx, pointXDevicePx, pointYDevicePx,
        SvgHostContext.STANDALONE);
  }
}
