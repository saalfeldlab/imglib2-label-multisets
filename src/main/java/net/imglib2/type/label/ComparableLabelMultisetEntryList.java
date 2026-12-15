package net.imglib2.type.label;

class ComparableLabelMultisetEntryList extends LabelMultisetEntryList implements Comparable<LabelMultisetEntryList> {

	private final LabelMultisetEntry ref;
	private final LabelMultisetEntry refTwo;

	ComparableLabelMultisetEntryList() {
		this(new LabelMultisetEntry(), new LabelMultisetEntry());
	}

	ComparableLabelMultisetEntryList(final LabelMultisetEntry ref, final LabelMultisetEntry refTwo) {

		this.ref = ref;
		this.refTwo = refTwo;
	}

	ComparableLabelMultisetEntryList(final LabelMultisetEntryList list) {
		this(list, new LabelMultisetEntry(), new LabelMultisetEntry());

	}
	ComparableLabelMultisetEntryList(final LabelMultisetEntryList list, final LabelMultisetEntry ref, final LabelMultisetEntry refTwo) {

		this.ref = ref;
		this.refTwo = refTwo;
		referToDataAt(list.data, list.getBaseOffset());
	}

	@Override public LabelMultisetEntry createRef() {

		return ref;
	}

	/// Compare `this` to `o`, results as described in
	/// [#compareWithRefs(LabelMultisetEntryList, LabelMultisetEntryList, LabelMultisetEntry, LabelMultisetEntry)]
	///
	/// For more allocation control, provide your own references and call
	/// [#compareWithRefs(LabelMultisetEntryList, LabelMultisetEntryList, LabelMultisetEntry, LabelMultisetEntry)].
	///
	/// This method is not thread-safe over the same instance.
	@Override public int compareTo(LabelMultisetEntryList o) {

		return compareWithRefs(this, o, ref, refTwo);
	}
}
