package lk.agritech.connect.farms;

/**
 * A plot of one owner, also one that was removed (ATC-025).
 *
 * @param id the plot ID
 * @param name the plot name
 * @param removed whether the farmer removed (archived) it
 */
public record OwnedPlot(long id, String name, boolean removed) {

}
