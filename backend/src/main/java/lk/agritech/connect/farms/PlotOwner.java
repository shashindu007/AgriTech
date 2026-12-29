package lk.agritech.connect.farms;

/**
 * Whose plot this is, for background jobs that tell the farmer something (ATC-038).
 * Private: never send it to another user.
 *
 * @param plotId the plot asked for
 * @param farmId the farm it belongs to
 * @param farmName the name the farmer gave this farm
 * @param farmerId the user who owns the farm
 */
public record PlotOwner(long plotId, long farmId, String farmName, long farmerId) {

}
