package net.imglib2.type.label;

import net.imglib2.img.array.ArrayImg;
import net.imglib2.img.array.ArrayRandomAccess;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Consumer;

import static net.imglib2.type.label.ArgMaxTest.EMPTY;
import static net.imglib2.type.label.ArgMaxTest.list;
import static net.imglib2.type.label.ArgMaxTest.serialize;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertTrue;

public class CopySetTest {

	private static final long[][] PIXELS = {
			EMPTY,
			{Label.BACKGROUND, 0},
			{Label.BACKGROUND, 5},
			{Label.INVALID, 3},
			{7, 2},
			{7, 2},
			{1, 4, 2, 4, 3, 1},
			{5, 2, Label.INVALID, 2},
			{9, 1, Label.OUTSIDE, 1, Label.MAX_ID, 1}
	};

	private static final long[] EMPTY_ARG_MAXES = {Label.BACKGROUND, Label.INVALID};

	public static ArrayImg<LabelMultisetType, VolatileLabelMultisetArray> imgOf(final long[][] pixels, final long emptyArgMax) {

		return imgOf(LabelUtils.fromBytes(serialize(pixels), pixels.length, emptyArgMax));
	}

	public static ArrayImg<LabelMultisetType, VolatileLabelMultisetArray> imgOf(final VolatileLabelMultisetArray access) {

		final ArrayImg<LabelMultisetType, VolatileLabelMultisetArray> img = new ArrayImg<>(access, new long[]{access.getArrayLength()}, new LabelMultisetType().getEntitiesPerPixel());
		img.setLinkedType(new LabelMultisetType(img));
		return img;
	}

	public static LabelMultisetType lmtAsVariable(final long[] pixel, final long emptyArgMax) {

		final LabelMultisetType variable = new LabelMultisetType(list(pixel));
		if (pixel.length == 0)
			variable.updateArgMax(emptyArgMax);
		return variable;
	}

	public static String describe(final LabelMultisetType type) {

		final StringBuilder description = new StringBuilder("argMax=").append(type.argMax()).append(':');
		for (final LabelMultisetType.Entry<Label> entry : type.entrySet())
			description.append(' ').append(entry.getElement().id()).append('x').append(entry.getCount());
		return description.toString();
	}

	private static String[] describeEach(final ArrayImg<LabelMultisetType, VolatileLabelMultisetArray> img) {

		final String[] descriptions = new String[(int)img.size()];
		final ArrayRandomAccess<LabelMultisetType> imgRa = img.randomAccess();
		for (int i = 0; i < descriptions.length; i++)
			descriptions[i] = describe(imgRa.setPositionAndGet(i));
		return descriptions;
	}

	private static String describe(final ArrayImg<LabelMultisetType, VolatileLabelMultisetArray> img) {

		return String.join(";", describeEach(img));
	}

	/* serialize the img's access, and read it back */
	private static String[] describeEachAfterSerializing(final ArrayImg<LabelMultisetType, VolatileLabelMultisetArray> img, final long emptyArgMax) {

		final VolatileLabelMultisetArray access = img.update(null);
		final byte[] bytes = new byte[LabelMultisetTypeDownscaler.getSerializedVolatileLabelMultisetArraySize(access)];
		LabelMultisetTypeDownscaler.serializeVolatileLabelMultisetArray(access, bytes);
		return describeEach(imgOf(LabelUtils.fromBytes(bytes, access.getArrayLength(), emptyArgMax)));
	}

	private static void forEachSource(final Consumer<LabelMultisetType> check) {

		for (final long emptyArgMax : EMPTY_ARG_MAXES) {
			final ArrayImg<LabelMultisetType, VolatileLabelMultisetArray> img = imgOf(PIXELS, emptyArgMax);
			final ArrayRandomAccess<LabelMultisetType> imgRa = img.randomAccess();
			for (int i = 0; i < PIXELS.length; i++) {
				LabelMultisetType imgBackedType = imgRa.setPositionAndGet(i);
				check.accept(imgBackedType);

				LabelMultisetType variableBackedType = lmtAsVariable(PIXELS[i], emptyArgMax);
				check.accept(variableBackedType);
			}
		}
	}

	/* [Id, Count] pairs for 300 entries; the highest count is in the middle of the list */
	private static long[] manyEntries() {

		final long[] manyEntries = new long[600];
		for (int i = 0; i < 300; i++) {
			manyEntries[2 * i] = i + 1;
			manyEntries[2 * i + 1] = i % 7 + 1;
		}
		manyEntries[2 * 149 + 1] = 1_000_000;
		return manyEntries;
	}

	private static Map<String, LabelMultisetType> copyAndSet(final LabelMultisetType source) {

		final LabelMultisetType set = new LabelMultisetType(list(10, 9, 11, 9, 12, 9));
		set.set(source);
		final Map<String, LabelMultisetType> derived = new LinkedHashMap<>();
		derived.put("copy", source.copy());
		derived.put("set", set);
		return derived;
	}

	@Test
	public void matchesTheSource() {

		forEachSource(source -> {
			final String expected = describe(source);
			copyAndSet(source).forEach((name, derived) -> {
				final String message = name + " of " + expected;
				assertNotSame(message, source, derived);
				assertEquals(message, expected, describe(derived));
				assertTrue(message, source.valueEquals(derived));
				assertEquals(message, source, derived);
				assertEquals(message, 0, source.compareTo(derived));
				assertEquals(message, source.listHashCode(), derived.listHashCode());
			});
		});
	}

	@Test
	public void doesntModifySourceAfter() {

		for (final long emptyArgMax : EMPTY_ARG_MAXES) {
			/* img backed instances */
			final ArrayImg<LabelMultisetType, VolatileLabelMultisetArray> img = imgOf(PIXELS, emptyArgMax);
			final String imgBefore = describe(img);
			final ArrayRandomAccess<LabelMultisetType> imgRa = img.randomAccess();
			for (int i = 0; i < PIXELS.length; i++) {
				final String pixel = "pixel " + i;
				copyAndSet(imgRa.setPositionAndGet(i)).forEach((name, lmt) -> {
					lmt.add(999, 50);
					lmt.add(7, 100);
					assertEquals(pixel + " " + name + " after adds", 7, lmt.argMax());
					assertEquals(pixel + " " + name + " after adds", imgBefore, describe(img));
					lmt.clear();
					assertEquals(pixel + " " + name + " after clear", imgBefore, describe(img));
					lmt.add(5, 1);
					assertEquals(pixel + " " + name + " after clear and add", "argMax=5: 5x1", describe(lmt));
					assertEquals(pixel + " " + name + " after clear and add", imgBefore, describe(img));
				});
			}

			/* variable type instances */
			for (final long[] pixel : PIXELS) {
				final LabelMultisetType source = lmtAsVariable(pixel, emptyArgMax);
				final String sourceBefore = describe(source);
				final Map<String, LabelMultisetType> copyAndSet = copyAndSet(source);
				copyAndSet.forEach((name, lmt) -> {
					lmt.add(7, 100);
					lmt.add(999, 50);
					assertEquals(name, sourceBefore, describe(source));
				});

				final Map<String, String> before = new LinkedHashMap<>();
				copyAndSet.forEach((name, derived) -> before.put(name, describe(derived)));
				source.add(1000, 500);
				source.clear();
				copyAndSet.forEach((name, derived) -> assertEquals(name, before.get(name), describe(derived)));
			}
		}
	}

	@Test
	public void setOnImgWritesToTheImg() {

		for (final long emptyArgMax : EMPTY_ARG_MAXES) {
			for (int target = 0; target < PIXELS.length; target++) {
				for (int source = 0; source < PIXELS.length; source++) {
					final String pair = "target " + target + " source " + source + " emptyArgMax " + emptyArgMax;
					final ArrayImg<LabelMultisetType, VolatileLabelMultisetArray> img = imgOf(PIXELS, emptyArgMax);
					final String[] expected = describeEach(img);
					expected[target] = expected[source];

					/* `getAt` makes a new access each time, so these are different type instances */
					final ArrayRandomAccess<LabelMultisetType> targetRa = img.randomAccess();
					targetRa.setPositionAndGet(target).set(img.getAt(source));

					/* only the target pixel changes, including when other pixels shared its list */
					assertArrayEquals(pair, expected, describeEach(img));

					/* the type is still attached, and follows its access */
					for (int pixel = 0; pixel < PIXELS.length; pixel++)
						assertEquals(pair + " pixel " + pixel, expected[pixel], describe(targetRa.setPositionAndGet(pixel)));
				}
			}
		}
	}

	@Test
	public void setOnImgIsSerialized() {

		for (final long emptyArgMax : EMPTY_ARG_MAXES) {
			for (int target = 0; target < PIXELS.length; target++) {
				for (int source = 0; source < PIXELS.length; source++) {
					final ArrayImg<LabelMultisetType, VolatileLabelMultisetArray> img = imgOf(PIXELS, emptyArgMax);
					final String[] expected = describeEach(img);
					expected[target] = expected[source];

					img.getAt(target).set(img.getAt(source));

					assertArrayEquals("target " + target + " source " + source + " emptyArgMax " + emptyArgMax, expected, describeEachAfterSerializing(img, emptyArgMax));
				}
			}
		}
	}

	@Test
	public void repeatedSetOnImgKeepsTheListDataBounded() {

		final ArrayImg<LabelMultisetType, VolatileLabelMultisetArray> img = imgOf(new long[][]{{1, 1}, {2, 2}, {3, 3}}, Label.BACKGROUND);
		final VolatileLabelMultisetArray access = img.update(null);
		final long usedBefore = access.getListDataUsedSizeInBytes();
		final String[] expected = describeEach(img);

		final int sets = 2000;
		for (int set = 0; set < sets; set++) {
			final int source = 1 + set % 2;
			expected[0] = expected[source];
			img.getAt(0).set(img.getAt(source));
		}

		assertArrayEquals(expected, describeEach(img));
		assertArrayEquals(expected, describeEachAfterSerializing(img, Label.BACKGROUND));
		/* each set appends one small list, so growth is linear, and the spare size is a fraction of the used size */
		assertTrue(access.getListDataUsedSizeInBytes() <= usedBefore + sets * 40L);
		assertTrue(access.getListData().size() <= 2 * access.getListDataUsedSizeInBytes() + 64);
	}

	@Test
	public void setOnImgWithALongerListLeavesTheNextListAlone() {

		final long[][] pixels = {{10, 1}, {20, 1}, {30, 1, 31, 1, 32, 1}};
		final ArrayImg<LabelMultisetType, VolatileLabelMultisetArray> img = imgOf(pixels, Label.BACKGROUND);
		final String[] expected = describeEach(img);
		expected[0] = expected[2];

		img.getAt(0).set(img.getAt(2));

		assertArrayEquals(expected, describeEach(img));
	}

	@Test
	public void setOnImgHandlesManyEntries() {

		final ArrayImg<LabelMultisetType, VolatileLabelMultisetArray> img = imgOf(new long[][]{EMPTY, manyEntries(), {3, 1}}, Label.BACKGROUND);
		final String[] expected = describeEach(img);
		expected[0] = expected[1];
		expected[2] = expected[1];

		img.getAt(0).set(img.getAt(1));
		img.getAt(2).set(img.getAt(1));

		assertArrayEquals(expected, describeEach(img));
		assertArrayEquals(expected, describeEachAfterSerializing(img, Label.BACKGROUND));
	}

	@Test
	public void setOnImgLeavesPixelsSharingTheListAlone() {

		final long[][] pixels = {{7, 2}, {7, 2}, {7, 2}, {3, 1}};
		final ArrayImg<LabelMultisetType, VolatileLabelMultisetArray> img = imgOf(pixels, Label.BACKGROUND);
		final String[] expected = describeEach(img);
		expected[0] = "argMax=9: 9x2";

		img.getAt(0).set(lmtAsVariable(new long[]{9, 2}, Label.BACKGROUND));

		assertArrayEquals(expected, describeEach(img));
	}

	@Test
	public void setOnImgFromAnotherTypeOverTheSamePixelKeepsTheValue() {

		final ArrayImg<LabelMultisetType, VolatileLabelMultisetArray> img = imgOf(PIXELS, Label.BACKGROUND);
		final String[] expected = describeEach(img);

		/* `getAt` makes a new access each time, so these are different type instances over the same pixel */
		img.getAt(0).set(img.getAt(0));

		assertArrayEquals(expected, describeEach(img));
	}

	@Test
	public void setOnImgFromAPixelSharingTheTargetsListKeepsTheValue() {

		final long[][] pixels = {{7, 2}, {7, 2}, {3, 1}};
		final ArrayImg<LabelMultisetType, VolatileLabelMultisetArray> img = imgOf(pixels, Label.BACKGROUND);
		final String[] expected = describeEach(img);

		img.getAt(0).set(img.getAt(1));

		assertArrayEquals(expected, describeEach(img));
	}

	@Test
	public void setFromItselfKeepsTheValue() {

		for (final long emptyArgMax : EMPTY_ARG_MAXES) {
			final ArrayImg<LabelMultisetType, VolatileLabelMultisetArray> img = imgOf(PIXELS, emptyArgMax);
			final String[] imgBefore = describeEach(img);
			final ArrayRandomAccess<LabelMultisetType> imgRa = img.randomAccess();
			for (int i = 0; i < PIXELS.length; i++) {
				final LabelMultisetType lmtOverImg = imgRa.setPositionAndGet(i);
				lmtOverImg.set(lmtOverImg);
				assertEquals("image-backed pixel " + i, imgBefore[i], describe(lmtOverImg));
				assertArrayEquals("image-backed pixel " + i, imgBefore, describeEach(img));

				/* the type is still attached, and follows its access */
				final int next = (i + 1) % PIXELS.length;
				assertEquals("image-backed pixel " + i, imgBefore[next], describe(imgRa.setPositionAndGet(next)));

				final LabelMultisetType lmtAsVariable = lmtAsVariable(PIXELS[i], emptyArgMax);
				final String variableBackedBefore = describe(lmtAsVariable);
				lmtAsVariable.set(lmtAsVariable);
				assertEquals("variable pixel " + i, variableBackedBefore, describe(lmtAsVariable));
			}
		}
	}

	@Test
	public void emptyPixelIsValid() {

		for (final long emptyArgMax : EMPTY_ARG_MAXES) {
			final ArrayImg<LabelMultisetType, VolatileLabelMultisetArray> img = imgOf(PIXELS, emptyArgMax);
			final String imgBefore = describe(img);
			copyAndSet(img.getAt(0)).forEach((name, lmt) -> {
				assertEquals(name, emptyArgMax, lmt.argMax());
				assertTrue(name, lmt.isEmpty());
				lmt.add(5, 1);
				assertEquals(name, "argMax=5: 5x1", describe(lmt));
				assertEquals(name, imgBefore, describe(img));
			});
		}
	}

	@Test
	public void handlesManyEntries() {

		final long[] manyEntries = manyEntries();
		final long[][] pixels = {EMPTY, manyEntries, {3, 1}};

		final ArrayImg<LabelMultisetType, VolatileLabelMultisetArray> img = imgOf(pixels, Label.BACKGROUND);
		final LabelMultisetType[] sources = {img.getAt(1), lmtAsVariable(manyEntries, Label.BACKGROUND)};
		for (final LabelMultisetType source : sources) {
			final String expected = describe(source);
			assertEquals(150, source.argMax());
			copyAndSet(source).forEach((name, lmt) -> {
				assertEquals(name, expected, describe(lmt));
				lmt.add(1000, 5);
				assertEquals(name, expected, describe(source));
			});
		}
	}

	@Test
	public void setOnImgWithTheValueAlreadyThereKeepsTheListData() {

		final VolatileLabelMultisetArray access = LabelUtils.fromBytes(serialize(PIXELS), PIXELS.length, Label.BACKGROUND);
		final ArrayImg<LabelMultisetType, VolatileLabelMultisetArray> img = imgOf(access);
		final String[] expected = describeEach(img);
		final long usedSize = access.getListDataUsedSizeInBytes();

		final ArrayRandomAccess<LabelMultisetType> imgRa = img.randomAccess();
		for (int i = 0; i < PIXELS.length; i++)
			imgRa.setPositionAndGet(i).set(lmtAsVariable(PIXELS[i], Label.BACKGROUND));

		assertArrayEquals(expected, describeEach(img));
		assertEquals(usedSize, access.getListDataUsedSizeInBytes());
	}

	@Test
	public void setOnImgOfNeighboringPixelsWithOneValueAppendsItOnce() {

		final long[][] pixels = {{3, 1}, {4, 1}, {5, 1}, {6, 1}, {7, 1}};
		final VolatileLabelMultisetArray access = LabelUtils.fromBytes(serialize(pixels), pixels.length, Label.BACKGROUND);
		final ArrayImg<LabelMultisetType, VolatileLabelMultisetArray> img = imgOf(access);
		final LabelMultisetType value = lmtAsVariable(new long[]{9, 2, 10, 1}, Label.BACKGROUND);

		final ArrayRandomAccess<LabelMultisetType> imgRa = img.randomAccess();
		imgRa.setPositionAndGet(0).set(value);
		final long usedSizeAfterFirst = access.getListDataUsedSizeInBytes();
		for (int i = 1; i < 4; i++)
			imgRa.setPositionAndGet(i).set(value);

		assertEquals(usedSizeAfterFirst, access.getListDataUsedSizeInBytes());
		final String[] expected = {describe(value), describe(value), describe(value), describe(value), "argMax=7: 7x1"};
		assertArrayEquals(expected, describeEach(img));
		assertArrayEquals(expected, describeEachAfterSerializing(img, Label.BACKGROUND));
	}

	@Test
	public void setOnImgOfAlternatingValuesFromSeparateTypesAppendsEachOnce() {

		final long[][] pixels = {{3, 1}, {4, 1}, {5, 1}, {6, 1}, {7, 1}, {8, 1}};
		final VolatileLabelMultisetArray access = LabelUtils.fromBytes(serialize(pixels), pixels.length, Label.BACKGROUND);
		final ArrayImg<LabelMultisetType, VolatileLabelMultisetArray> img = imgOf(access);
		final LabelMultisetType first = lmtAsVariable(new long[]{9, 2, 10, 1}, Label.BACKGROUND);
		final LabelMultisetType second = lmtAsVariable(new long[]{11, 3}, Label.BACKGROUND);

		/* `getAt` makes a new type each time, so only the access can remember the appended lists */
		img.getAt(0).set(first);
		img.getAt(1).set(second);
		final long usedSizeAfterBoth = access.getListDataUsedSizeInBytes();
		for (int i = 2; i < pixels.length; i++)
			img.getAt(i).set(i % 2 == 0 ? first : second);

		assertEquals(usedSizeAfterBoth, access.getListDataUsedSizeInBytes());
		final String[] expected = new String[pixels.length];
		for (int i = 0; i < pixels.length; i++)
			expected[i] = describe(i % 2 == 0 ? first : second);
		assertArrayEquals(expected, describeEach(img));
		assertArrayEquals(expected, describeEachAfterSerializing(img, Label.BACKGROUND));
	}

	@Test
	public void setOnImgFromConcurrentThreadsOnSeparatePixelsAppendsEachValueOnce() throws Exception {

		final int numPixels = 20_000;
		final int numThreads = 8;
		final long[][] values = {{9, 2, 10, 1}, {11, 3}, {12, 1, 13, 1, 14, 1}, {15, 4}, {16, 1}};
		final long[][] pixels = new long[numPixels][];
		Arrays.fill(pixels, new long[]{1, 1});

		final ExecutorService threads = Executors.newFixedThreadPool(numThreads);
		try {
			for (int repetition = 0; repetition < 20; repetition++) {
				final VolatileLabelMultisetArray access = LabelUtils.fromBytes(serialize(pixels), numPixels, Label.BACKGROUND);
				final ArrayImg<LabelMultisetType, VolatileLabelMultisetArray> img = imgOf(access);
				final long usedSizeBefore = access.getListDataUsedSizeInBytes();

				final List<Future<?>> writes = new ArrayList<>();
				for (int thread = 0; thread < numThreads; thread++) {
					final int first = thread;
					writes.add(threads.submit(() -> {
						final ArrayRandomAccess<LabelMultisetType> imgRa = img.randomAccess();
						for (int i = first; i < numPixels; i += numThreads)
							imgRa.setPositionAndGet(i).set(lmtAsVariable(values[i % values.length], Label.BACKGROUND));
					}));
				}
				for (final Future<?> write : writes)
					write.get();

				long listSizes = 0;
				for (final long[] value : values)
					listSizes += lmtAsVariable(value, Label.BACKGROUND).labelMultisetEntries().getSizeInBytes();
				assertEquals(usedSizeBefore + listSizes, access.getListDataUsedSizeInBytes());
				final ArrayRandomAccess<LabelMultisetType> imgRa = img.randomAccess();
				for (int i = 0; i < numPixels; i++)
					assertEquals("pixel " + i, describe(lmtAsVariable(values[i % values.length], Label.BACKGROUND)), describe(imgRa.setPositionAndGet(i)));
			}
		} finally {
			threads.shutdown();
		}
	}

	@Test
	public void setOnImgOfOnePixelSharingTheAppendedListLeavesTheOthersAlone() {

		final long[][] pixels = {{3, 1}, {4, 1}, {5, 1}};
		final ArrayImg<LabelMultisetType, VolatileLabelMultisetArray> img = imgOf(pixels, Label.BACKGROUND);
		final LabelMultisetType shared = lmtAsVariable(new long[]{9, 2}, Label.BACKGROUND);

		final ArrayRandomAccess<LabelMultisetType> imgRa = img.randomAccess();
		for (int i = 0; i < 3; i++)
			imgRa.setPositionAndGet(i).set(shared);
		imgRa.setPositionAndGet(1).set(lmtAsVariable(new long[]{4, 1}, Label.BACKGROUND));

		assertArrayEquals(new String[]{describe(shared), "argMax=4: 4x1", describe(shared)}, describeEach(img));
	}

	@Test
	public void editOnImgOfAPixelSharingItsListLeavesTheOthersAlone() {

		final long[][] pixels = {{7, 2}, {7, 2}, {7, 2}};
		final ArrayImg<LabelMultisetType, VolatileLabelMultisetArray> img = imgOf(pixels, Label.BACKGROUND);
		final String unchanged = describe(img.getAt(0));
		final Map<String, Consumer<LabelMultisetType>> edits = new LinkedHashMap<>();
		edits.put("add", lmt -> lmt.add(9, 5));
		edits.put("addAll", lmt -> lmt.addAll(list(new long[]{9, 5})));
		edits.put("set", lmt -> lmt.set(9, 5));
		edits.put("setAll", lmt -> lmt.set(list(new long[]{9, 5})));
		edits.put("clear", LabelMultisetType::clear);

		for (final Map.Entry<String, Consumer<LabelMultisetType>> edit : edits.entrySet()) {
			final ArrayImg<LabelMultisetType, VolatileLabelMultisetArray> fresh = imgOf(pixels, Label.BACKGROUND);
			edit.getValue().accept(fresh.getAt(1));
			assertEquals(edit.getKey(), unchanged, describe(fresh.getAt(0)));
			assertEquals(edit.getKey(), unchanged, describe(fresh.getAt(2)));
		}
	}

	@Test
	public void editOnImgThatGrowsAListLeavesTheNextListAlone() {

		final long[][] pixels = {{10, 1}, {20, 1}, {30, 1}};
		final ArrayImg<LabelMultisetType, VolatileLabelMultisetArray> img = imgOf(pixels, Label.BACKGROUND);
		final String[] expected = describeEach(img);
		expected[0] = "argMax=10: 10x1 11x1 12x1";

		final LabelMultisetType first = img.getAt(0);
		first.add(11, 1);
		first.add(12, 1);

		assertArrayEquals(expected, describeEach(img));
		assertArrayEquals(expected, describeEachAfterSerializing(img, Label.BACKGROUND));
	}
}
