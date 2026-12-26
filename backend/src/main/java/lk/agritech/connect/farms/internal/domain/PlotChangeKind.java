package lk.agritech.connect.farms.internal.domain;

/**
 * What happened to a plot, in its history (ATC-015). Saved as text in
 * {@code plot_changes.kind}: never rename a value.
 */
public enum PlotChangeKind {

	/** The plot was added. */
	ADDED,

	/** One field changed; the row says which. */
	CHANGED,

	/** The plot was removed (archived). */
	REMOVED

}
