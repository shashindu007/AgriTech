package lk.agritech.connect.crops.internal.service;

import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import java.util.Optional;

import lk.agritech.connect.crops.CropCategory;
import lk.agritech.connect.crops.CropDetails;
import lk.agritech.connect.crops.CropResponse;
import lk.agritech.connect.crops.internal.repository.CropQueries;
import lk.agritech.connect.shared.error.ConflictException;
import lk.agritech.connect.shared.masterdata.MasterDataService;
import lk.agritech.connect.shared.masterdata.TranslatedNames;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;

/**
 * Two admins save the same name at the same moment: both pass the name check, and the
 * database refuses the second save. That must be a 409, not a 500.
 */
class CropListServiceTests {

	private static final TranslatedNames CARROT = new TranslatedNames("Carrot", "කැරට්", null);

	private final CropQueries queries = mock(CropQueries.class);

	private final CropListService service = new CropListService(this.queries, mock(MasterDataService.class));

	@Test
	void cropSavedByAnotherAdminAtTheSameMomentIs409() {
		given(this.queries.insertCrop(any())).willThrow(new DuplicateKeyException("crops_name_en_lower_uk"));

		assertThatExceptionOfType(ConflictException.class)
			.isThrownBy(() -> this.service.createCrop(new CropDetails(CARROT, CropCategory.VEGETABLE, null)))
			.withMessage(CropListService.CROP_NAME_TAKEN);
	}

	@Test
	void varietySavedByAnotherAdminAtTheSameMomentIs409() {
		given(this.queries.findCrop(1)).willReturn(Optional.of(mock(CropResponse.class)));
		given(this.queries.varietyNameTaken(anyInt(), anyString(), isNull())).willReturn(false);
		given(this.queries.insertVariety(anyInt(), any()))
			.willThrow(new DuplicateKeyException("crop_varieties_crop_id_name_lower_uk"));

		assertThatExceptionOfType(ConflictException.class)
			.isThrownBy(() -> this.service.createVariety(1, new TranslatedNames("Bg 360", null, null)))
			.withMessage(CropListService.VARIETY_NAME_TAKEN);
	}

}
