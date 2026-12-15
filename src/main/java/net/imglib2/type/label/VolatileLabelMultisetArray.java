package net.imglib2.type.label;

import net.imglib2.img.basictypeaccess.volatiles.VolatileAccess;
import net.imglib2.img.basictypeaccess.volatiles.VolatileArrayDataAccess;
import org.jctools.maps.NonBlockingHashMapLong;

public class VolatileLabelMultisetArray implements VolatileAccess, VolatileArrayDataAccess<VolatileLabelMultisetArray> {

  private boolean isValid = false;

  private final int[] data;

  private final long[] argMax;

  private final LongMappedAccessData listData;

  private long listDataUsedSizeInBytes;

	/**
	 * This does not cache all list offsets for this VLMA, only the list offsets appended since
	 * this object was created. It will not index existing lists and their offsets on construction.
	 * It will attempt to re-use list offsets when appending entries. They may duplicate some existing
	 * lists, but when serializing to disk, they will be de-duplicated anyway. This is just a runtime
	 * performance optimization to avoid all new data adding duplicate lists per new entry.
	 */
	private volatile NonBlockingHashMapLong<Integer> appendedListOffsetsCache = null;

  public VolatileLabelMultisetArray(final int numEntities, final boolean isValid, final long[] argMax) {

	this.data = new int[numEntities];
	this.argMax = argMax;
	listData = LongMappedAccessData.factory.createStorage(16);
	listDataUsedSizeInBytes = 0;
	this.isValid = isValid;
  }

  public VolatileLabelMultisetArray(
		  final int[] data,
		  final LongMappedAccessData listData,
		  final boolean isValid,
		  final long[] argMax) {

	this(data, listData, -1, isValid, argMax);
  }

  public VolatileLabelMultisetArray(
		  final int[] data,
		  final LongMappedAccessData listData,
		  final long listDataUsedSizeInBytes,
		  final boolean isValid,
		  final long[] argMax) {

	this.data = data;
	this.argMax = argMax;
	this.listData = listData;
	this.listDataUsedSizeInBytes = listDataUsedSizeInBytes;
	this.isValid = isValid;
  }

  public void getValue(final int index, final LabelMultisetEntryList ref) {

	ref.referToDataAt(listData, data[index]);
  }

  void setValue(
		  final int index,
		  final LabelMultisetEntryList entries,
		  final long entriesArgMax,
		  final LabelMultisetEntry entriesRef,
		  final LabelMultisetEntryList scratch,
		  final LabelMultisetEntry scratchRef) {

	getValue(index, scratch);
	if (LabelMultisetEntryList.compareWithRefs(scratch, entries, scratchRef, entriesRef) != 0)
	  data[index] = appendedListOffset(entries, entries.hashWithRef(entriesRef), entriesRef, scratch, scratchRef);
	argMax[index] = entriesArgMax;
  }

  private int appendedListOffset(
		  final LabelMultisetEntryList entries,
		  final long entriesHash,
		  final LabelMultisetEntry entriesRef,
		  final LabelMultisetEntryList scratch,
		  final LabelMultisetEntry scratchRef) {

	{ // for name reuse, no other reason.
	  final int cachedIdx = listIndexFromAppendCache(entries, entriesHash, scratch, entriesRef, scratchRef);
	  if (cachedIdx >= 0)
		return cachedIdx;
	}

	synchronized (this) {
	  /* unlikely, but may have been hashed on a different thread since the immediately previous check */
	  final int cachedIdx = listIndexFromAppendCache(entries, entriesHash, scratch, entriesRef, scratchRef);
	  if (cachedIdx >= 0)
		return cachedIdx;

	  /* handle the case when the used size in bytes is 0 or -1  */
	  final long usedSize = listDataUsedSizeInBytes;
	  final long offset = Math.max(usedSize < 0 ? listData.size() : usedSize, Integer.BYTES);

	  /* the list grows `listData` itself if it runs out of room */
	  scratch.createListAt(listData, offset);
	  scratch.addAll(entries);
	  listDataUsedSizeInBytes = offset + scratch.getSizeInBytes();

	  final int appendedOffset = Math.toIntExact(offset);
	  if (appendedListOffsetsCache == null)
		appendedListOffsetsCache = new NonBlockingHashMapLong<>();

	  appendedListOffsetsCache.put(entriesHash, Integer.valueOf(appendedOffset));
	  return appendedOffset;
	}
  }

  private int listIndexFromAppendCache(
		  final LabelMultisetEntryList entries,
		  final long entriesHash,
		  final LabelMultisetEntryList listRef,
		  final LabelMultisetEntry firstRef,
		  final LabelMultisetEntry secondRef) {

	final NonBlockingHashMapLong<Integer> offsets = appendedListOffsetsCache;
	if (offsets == null)
	  return -1; //no hash table

	final Integer offset = offsets.get(entriesHash);
	if (offset == null)
	  return -1; // no offset at entriesHash

	listRef.referToDataAt(listData, offset);
	return LabelMultisetEntryList.compareWithRefs(entries, listRef, firstRef, secondRef) == 0 ? offset : -1;
  }

  @Override
  public VolatileLabelMultisetArray createArray(final int numEntities) {

	return new VolatileLabelMultisetArray(numEntities, true, new long[]{Label.INVALID});
  }

  @Override
  public VolatileLabelMultisetArray createArray(final int numEntities, final boolean isValid) {

	return new VolatileLabelMultisetArray(numEntities, isValid, new long[]{Label.INVALID});
  }

  @Override
  public int[] getCurrentStorageArray() {

	return data;
  }

  public LongMappedAccessData getListData() {

	return listData;
  }

  public long getListDataUsedSizeInBytes() {

	return listDataUsedSizeInBytes;
  }

  public void setListDataUsedSizeInBytes(final long listDataUsedSizeInBytes) {

	this.listDataUsedSizeInBytes = listDataUsedSizeInBytes;
  }

  @Override
  public boolean isValid() {

	return isValid;
  }

  public int getRequiredNumberOfBytes() {

	return getRequiredNumberOfBytes(this);
  }

  public static int getRequiredNumberOfBytes(final VolatileLabelMultisetArray array) {

	return getRequiredNumberOfBytes(array.argMax.length, array.data, (int)array.getListDataUsedSizeInBytes());
  }

  public static int getRequiredNumberOfBytes(final int numArgMax, final int[] listOffsets, final int listSizeInBytes) {

	return 0
			+ Integer.BYTES + Long.BYTES * numArgMax
			+ Integer.BYTES * listOffsets.length
			+ listSizeInBytes;
  }

  @Override
  public int getArrayLength() {

	return this.data.length;
  }

  public long argMax(final int offset) {

  	if (data.length == 0)
	  return Label.INVALID;
	return this.argMax[offset];
  }

  public void setArgMax(final int offset, final long val) {

	this.argMax[offset] = val;
  }

  public long[] argMaxCopy() {

	return this.argMax.clone();
  }

  private int toIndex(final int offset) {

	return data[offset];
  }
}
