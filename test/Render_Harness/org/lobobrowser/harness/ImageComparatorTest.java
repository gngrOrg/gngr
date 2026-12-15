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

package org.lobobrowser.harness;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.lobobrowser.harness.ImageComparator.ComparisonConfig;
import org.lobobrowser.harness.ImageComparator.ComparisonResult;
import org.lobobrowser.harness.ImageComparator.RefEvaluation;
import org.lobobrowser.harness.ImageComparator.RefOutcome;
import org.lobobrowser.harness.ImageComparator.RefRelation;

class ImageComparatorTest {

  private static BufferedImage solidImage(final int w, final int h, final int argb) {
    final BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
    final Graphics2D g = img.createGraphics();
    try {
      g.setColor(new Color(argb, true));
      g.fillRect(0, 0, w, h);
    } finally {
      g.dispose();
    }
    return img;
  }

  @Test
  void grinderFuzzyChannelAndPixelCountThresholdsMatchSpec() {
    final BufferedImage ref = solidImage(20, 20, 0xFF646464);
    final BufferedImage withinChannel = solidImage(20, 20, 0xFF6D6D6D); // +9 per channel

    final ComparisonResult withinRes =
        ImageComparator.compare(withinChannel, ref, ComparisonConfig.GRINDER_FUZZY_DEFAULT);
    assertTrue(withinRes.matched);
    assertEquals(0, withinRes.diffPixels);
    assertNull(withinRes.diffBBox);

    // 24 differing pixels (+10 in red channel) pass (< 25), 25th differs and fails (>= 25).
    final BufferedImage nearLimit = solidImage(20, 20, 0xFF646464);
    for (int i = 0; i < 24; i++) {
      nearLimit.setRGB(i % 20, i / 20, 0xFF6E6464);
    }
    final ComparisonResult pass24 =
        ImageComparator.compare(nearLimit, ref, ComparisonConfig.GRINDER_FUZZY_DEFAULT);
    assertTrue(pass24.matched);
    assertEquals(24, pass24.diffPixels);

    nearLimit.setRGB(4, 1, 0xFF6E6464); // 25th pixel
    final ComparisonResult fail25 =
        ImageComparator.compare(nearLimit, ref, ComparisonConfig.GRINDER_FUZZY_DEFAULT);
    assertFalse(fail25.matched);
    assertEquals(25, fail25.diffPixels);

    final ComparisonResult scalePass =
        ImageComparator.compare(nearLimit, ref, ComparisonConfig.GRINDER_FUZZY_DEFAULT.withFailureScale(1.5));
    assertTrue(scalePass.matched);

    // Exact mode fails even on 1px delta 1.
    final BufferedImage delta1 = solidImage(20, 20, 0xFF646464);
    delta1.setRGB(3, 4, 0xFF656464);
    final ComparisonResult exactFail = ImageComparator.compare(delta1, ref, ComparisonConfig.EXACT);
    assertFalse(exactFail.matched);
    assertEquals(1, exactFail.diffPixels);
    assertEquals(new Rectangle(3, 4, 1, 1), exactFail.diffBBox);
  }

  @Test
  void computesBoundingBoxDimensionMismatchAndDiffImage() {
    final BufferedImage ref = solidImage(30, 20, 0xFFFFFFFF);
    final BufferedImage actual = solidImage(30, 20, 0xFFFFFFFF);
    actual.setRGB(3, 5, 0xFF0000FF);
    actual.setRGB(12, 9, 0xFF0000FF);

    final ComparisonResult res = ImageComparator.compare(actual, ref, ComparisonConfig.EXACT);
    assertFalse(res.matched);
    assertFalse(res.dimensionMismatch);
    assertEquals(2, res.diffPixels);
    assertEquals(new Rectangle(3, 5, 10, 5), res.diffBBox);

    final BufferedImage diffImg = ImageComparator.renderDiffImage(actual, ref, ComparisonConfig.EXACT);
    assertEquals(0xFFFF0000, diffImg.getRGB(3, 5));
    assertEquals(0xFFFF0000, diffImg.getRGB(12, 9));
    assertEquals(0xFFFFFFFF, diffImg.getRGB(0, 0));

    final BufferedImage smaller = solidImage(10, 10, 0xFFFFFFFF);
    final ComparisonResult dimFail = ImageComparator.compare(smaller, ref, ComparisonConfig.GRINDER_FUZZY_DEFAULT);
    assertFalse(dimFail.matched);
    assertTrue(dimFail.dimensionMismatch);
    assertEquals(new Rectangle(0, 0, 30, 20), dimFail.diffBBox);
    assertNotNull(dimFail.diffBBox);
  }

  @Test
  void evaluatesMatchOrAndMismatchAndSemantics() {
    final BufferedImage img = solidImage(10, 10, 0xFF112233);
    final ComparisonResult pass = new ComparisonResult(true, false, 0, 100, 0.0, null);
    final ComparisonResult fail = new ComparisonResult(false, false, 50, 100, 0.5, new Rectangle(0, 0, 10, 5));

    // Multiple MATCH refs use OR
    final RefEvaluation orPass = ImageComparator.evaluateRefs(List.of(
        new RefOutcome("ref1", RefRelation.MATCH, img, fail),
        new RefOutcome("ref2", RefRelation.MATCH, img, pass)));
    assertTrue(orPass.passed);
    assertEquals("ref2", orPass.primaryOutcome.refPath);

    // MISMATCH must NOT match
    final RefEvaluation mismatchPass = ImageComparator.evaluateRefs(List.of(
        new RefOutcome("ref1", RefRelation.MATCH, img, pass),
        new RefOutcome("bad", RefRelation.MISMATCH, img, fail)));
    assertTrue(mismatchPass.passed);

    final RefEvaluation mismatchFail = ImageComparator.evaluateRefs(List.of(
        new RefOutcome("ref1", RefRelation.MATCH, img, pass),
        new RefOutcome("bad", RefRelation.MISMATCH, img, pass)));
    assertFalse(mismatchFail.passed);
    assertEquals("bad", mismatchFail.primaryOutcome.refPath);
  }

  @Test
  void fastAndFallbackImageFormatsAndSubimagesProduceExactResults() {
    // Same instance and identical distinct TYPE_INT_ARGB copies take the fast path.
    final BufferedImage argb1 = solidImage(16, 12, 0xFF204060);
    final BufferedImage argb2 = solidImage(16, 12, 0xFF204060);
    final ComparisonResult sameInst = ImageComparator.compare(argb1, argb1, ComparisonConfig.EXACT);
    assertTrue(sameInst.matched);
    assertEquals(0, sameInst.diffPixels);
    final ComparisonResult equalCopy = ImageComparator.compare(argb1, argb2, ComparisonConfig.EXACT);
    assertTrue(equalCopy.matched);
    assertEquals(0, equalCopy.diffPixels);

    // Non-ARGB formats (TYPE_INT_RGB and TYPE_4BYTE_ABGR) use the bulk fallback path.
    final BufferedImage rgbImg = new BufferedImage(16, 12, BufferedImage.TYPE_INT_RGB);
    final BufferedImage abgrImg = new BufferedImage(16, 12, BufferedImage.TYPE_4BYTE_ABGR);
    for (int y = 0; y < 12; y++) {
      for (int x = 0; x < 16; x++) {
        rgbImg.setRGB(x, y, 0xFF102030);
        abgrImg.setRGB(x, y, 0xFF102030);
      }
    }
    assertTrue(ImageComparator.compare(rgbImg, abgrImg, ComparisonConfig.EXACT).matched);
    abgrImg.setRGB(14, 10, 0xFF102090);
    final ComparisonResult nonArgbDiff = ImageComparator.compare(rgbImg, abgrImg, ComparisonConfig.EXACT);
    assertFalse(nonArgbDiff.matched);
    assertEquals(1, nonArgbDiff.diffPixels);
    assertEquals(new Rectangle(14, 10, 1, 1), nonArgbDiff.diffBBox);

    // Subimages have non-zero raster offsets and parent scanline strides; must use bulk fallback.
    final BufferedImage parentA = solidImage(20, 20, 0xFFFFFFFF);
    final BufferedImage parentB = solidImage(20, 20, 0xFFFFFFFF);
    parentA.setRGB(0, 0, 0xFF000000); // Outside subimage; must be ignored
    parentA.setRGB(6, 7, 0xFF00AA00); // At (2, 2) inside subimage (4, 5, 8x6)
    final BufferedImage subA = parentA.getSubimage(4, 5, 8, 6);
    final BufferedImage subB = parentB.getSubimage(4, 5, 8, 6);
    final ComparisonResult subDiff = ImageComparator.compare(subA, subB, ComparisonConfig.EXACT);
    assertFalse(subDiff.matched);
    assertEquals(1, subDiff.diffPixels);
    assertEquals(new Rectangle(2, 2, 1, 1), subDiff.diffBBox);

    final BufferedImage subDiffImg = ImageComparator.renderDiffImage(subA, subB, ComparisonConfig.EXACT);
    assertEquals(0xFFFF0000, subDiffImg.getRGB(2, 2));
    assertEquals(0xFFFFFFFF, subDiffImg.getRGB(0, 0));

    // Mismatched dimensions in renderDiffImage fill non-overlapping bands with red.
    final BufferedImage small = solidImage(4, 3, 0xFFFFFFFF);
    final BufferedImage large = solidImage(6, 5, 0xFFFFFFFF);
    small.setRGB(1, 1, 0xFF000000);
    final BufferedImage mismatchDiffImg = ImageComparator.renderDiffImage(small, large, ComparisonConfig.EXACT);
    assertEquals(6, mismatchDiffImg.getWidth());
    assertEquals(5, mismatchDiffImg.getHeight());
    assertEquals(0xFFFFFFFF, mismatchDiffImg.getRGB(0, 0));
    assertEquals(0xFFFF0000, mismatchDiffImg.getRGB(1, 1));
    assertEquals(0xFFFF0000, mismatchDiffImg.getRGB(5, 0));
    assertEquals(0xFFFF0000, mismatchDiffImg.getRGB(0, 4));
  }
}
