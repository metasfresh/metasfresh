package de.metas.tourplanning.api.impl;

import com.google.common.collect.ImmutableList;
import de.metas.bpartner.BPartnerId;
import de.metas.bpartner.BPartnerLocationId;
import de.metas.tourplanning.api.ITourDAO;
import de.metas.tourplanning.model.I_M_Tour;
import de.metas.tourplanning.model.I_M_TourVersion;
import de.metas.tourplanning.model.I_M_TourVersionLine;
import de.metas.tourplanning.model.TourId;
import de.metas.tourplanning.model.TourVersionId;
import de.metas.util.Services;
import org.adempiere.ad.persistence.TableModelLoader;
import org.adempiere.test.AdempiereTestHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;

public class TourDAOActiveRecordsTest
{
	private ITourDAO tourDAO;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		tourDAO = Services.get(ITourDAO.class);
	}

	@Test
	public void retrieveActiveTourVersionLinesByLocationIds_onlyActiveLinesOfTheLocations()
	{
		final I_M_TourVersionLine line = line(100, true);
		line(100, false);
		line(101, true);

		assertThat(tourDAO.retrieveActiveTourVersionLinesByLocationIds(ImmutableList.of(locationId(100))))
				.extracting(I_M_TourVersionLine::getM_TourVersionLine_ID)
				.containsExactly(line.getM_TourVersionLine_ID());
		assertThat(tourDAO.retrieveActiveTourVersionLinesByLocationIds(ImmutableList.of())).isEmpty();
	}

	@Test
	public void retrieveActiveTourVersionLinesByLocationIds_moreIdsThanFitOneQuery()
	{
		final int lastLocationRepoId = TableModelLoader.MAX_IDS_PER_QUERY + 1;
		line(1, true);
		line(lastLocationRepoId, true);
		final List<BPartnerLocationId> locationIds = new ArrayList<>();
		for (int repoId = 1; repoId <= lastLocationRepoId; repoId++)
		{
			locationIds.add(locationId(repoId));
		}

		assertThat(tourDAO.retrieveActiveTourVersionLinesByLocationIds(locationIds))
				.extracting(I_M_TourVersionLine::getC_BPartner_Location_ID)
				.containsExactlyInAnyOrder(1, lastLocationRepoId);
	}

	@Test
	public void retrieveActiveTourVersions_byIdsAndByTourIds()
	{
		final I_M_TourVersion version = version(200, true);
		final I_M_TourVersion inactive = version(200, false);
		final I_M_TourVersion otherTour = version(201, true);

		assertThat(tourDAO.retrieveActiveTourVersionsByIds(ImmutableList.of(TourVersionId.ofRepoId(version.getM_TourVersion_ID()), TourVersionId.ofRepoId(inactive.getM_TourVersion_ID()))))
				.extracting(I_M_TourVersion::getM_TourVersion_ID)
				.containsExactly(version.getM_TourVersion_ID());
		assertThat(tourDAO.retrieveActiveTourVersionsByTourIds(ImmutableList.of(TourId.ofRepoId(200))))
				.extracting(I_M_TourVersion::getM_TourVersion_ID)
				.containsExactly(version.getM_TourVersion_ID())
				.doesNotContain(otherTour.getM_TourVersion_ID());
	}

	@Test
	public void getActiveByIds_leavesOutInactiveTours()
	{
		final I_M_Tour tour = tour(true);
		final I_M_Tour inactive = tour(false);
		tour(true);

		assertThat(tourDAO.getActiveByIds(ImmutableList.of(TourId.ofRepoId(tour.getM_Tour_ID()), TourId.ofRepoId(inactive.getM_Tour_ID()))))
				.extracting(I_M_Tour::getM_Tour_ID)
				.containsExactly(tour.getM_Tour_ID());
	}

	private static BPartnerLocationId locationId(final int repoId)
	{
		return BPartnerLocationId.ofRepoId(BPartnerId.ofRepoId(1), repoId);
	}

	private static I_M_TourVersionLine line(final int locationRepoId, final boolean active)
	{
		final I_M_TourVersionLine line = newInstance(I_M_TourVersionLine.class);
		line.setC_BPartner_Location_ID(locationRepoId);
		line.setIsActive(active);
		saveRecord(line);
		return line;
	}

	private static I_M_TourVersion version(final int tourRepoId, final boolean active)
	{
		final I_M_TourVersion version = newInstance(I_M_TourVersion.class);
		version.setM_Tour_ID(tourRepoId);
		version.setIsActive(active);
		saveRecord(version);
		return version;
	}

	private static I_M_Tour tour(final boolean active)
	{
		final I_M_Tour tour = newInstance(I_M_Tour.class);
		tour.setIsActive(active);
		saveRecord(tour);
		return tour;
	}
}
