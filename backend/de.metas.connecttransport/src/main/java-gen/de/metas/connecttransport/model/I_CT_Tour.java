package de.metas.connecttransport.model;

import javax.annotation.Nullable;
import org.adempiere.model.ModelColumn;

/** Generated Interface for CT_Tour
 *  @author metasfresh (generated) 
 */
@SuppressWarnings("unused")
public interface I_CT_Tour 
{

	String Table_Name = "CT_Tour";

//	/** AD_Table_ID=542666 */
//	int Table_ID = org.compiere.model.MTable.getTable_ID(Table_Name);


	/**
	 * Get Client.
	 * Client/Tenant for this installation.
	 *
	 * <br>Type: TableDir
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getAD_Client_ID();

	String COLUMNNAME_AD_Client_ID = "AD_Client_ID";

	/**
	 * Set Organisation.
	 * Organisational entity within client
	 *
	 * <br>Type: Search
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setAD_Org_ID (int AD_Org_ID);

	/**
	 * Get Organisation.
	 * Organisational entity within client
	 *
	 * <br>Type: Search
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getAD_Org_ID();

	String COLUMNNAME_AD_Org_ID = "AD_Org_ID";

	/**
	 * Get Created.
	 * Date this record was created
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	java.sql.Timestamp getCreated();

	ModelColumn<I_CT_Tour, Object> COLUMN_Created = new ModelColumn<>(I_CT_Tour.class, "Created", null);
	String COLUMNNAME_Created = "Created";

	/**
	 * Get Created By.
	 * User who created this records
	 *
	 * <br>Type: Table
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getCreatedBy();

	String COLUMNNAME_CreatedBy = "CreatedBy";

	/**
	 * Set CT tour.
	 * Tour in the Connect-Transport interface.
	 *
	 * <br>Type: ID
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setCT_Tour_ID (int CT_Tour_ID);

	/**
	 * Get CT tour.
	 * Tour in the Connect-Transport interface.
	 *
	 * <br>Type: ID
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getCT_Tour_ID();

	ModelColumn<I_CT_Tour, Object> COLUMN_CT_Tour_ID = new ModelColumn<>(I_CT_Tour.class, "CT_Tour_ID", null);
	String COLUMNNAME_CT_Tour_ID = "CT_Tour_ID";

	/**
	 * Set Driver e-mail.
	 * E-mail address of the driver according to Connect-Transport.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setDriverEMail (@Nullable java.lang.String DriverEMail);

	/**
	 * Get Driver e-mail.
	 * E-mail address of the driver according to Connect-Transport.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.lang.String getDriverEMail();

	ModelColumn<I_CT_Tour, Object> COLUMN_DriverEMail = new ModelColumn<>(I_CT_Tour.class, "DriverEMail", null);
	String COLUMNNAME_DriverEMail = "DriverEMail";

	/**
	 * Set Driver.
	 * Name of the driver according to Connect-Transport.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setDriverName (@Nullable java.lang.String DriverName);

	/**
	 * Get Driver.
	 * Name of the driver according to Connect-Transport.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.lang.String getDriverName();

	ModelColumn<I_CT_Tour, Object> COLUMN_DriverName = new ModelColumn<>(I_CT_Tour.class, "DriverName", null);
	String COLUMNNAME_DriverName = "DriverName";

	/**
	 * Set Active.
	 * The record is active in the system
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setIsActive (boolean IsActive);

	/**
	 * Get Active.
	 * The record is active in the system
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	boolean isActive();

	ModelColumn<I_CT_Tour, Object> COLUMN_IsActive = new ModelColumn<>(I_CT_Tour.class, "IsActive", null);
	String COLUMNNAME_IsActive = "IsActive";

	/**
	 * Set Finished.
	 * The tour was finished according to Connect-Transport.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setIsFinished (boolean IsFinished);

	/**
	 * Get Finished.
	 * The tour was finished according to Connect-Transport.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	boolean isFinished();

	ModelColumn<I_CT_Tour, Object> COLUMN_IsFinished = new ModelColumn<>(I_CT_Tour.class, "IsFinished", null);
	String COLUMNNAME_IsFinished = "IsFinished";

	/**
	 * Set Tour Instance.
	 *
	 * <br>Type: TableDir
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setM_Tour_Instance_ID (int M_Tour_Instance_ID);

	/**
	 * Get Tour Instance.
	 *
	 * <br>Type: TableDir
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getM_Tour_Instance_ID();

	ModelColumn<I_CT_Tour, Object> COLUMN_M_Tour_Instance_ID = new ModelColumn<>(I_CT_Tour.class, "M_Tour_Instance_ID", null);
	String COLUMNNAME_M_Tour_Instance_ID = "M_Tour_Instance_ID";

	/**
	 * Set Tour reference.
	 * Reference of the tour in the Connect-Transport interface.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setTourRef (@Nullable java.lang.String TourRef);

	/**
	 * Get Tour reference.
	 * Reference of the tour in the Connect-Transport interface.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.lang.String getTourRef();

	ModelColumn<I_CT_Tour, Object> COLUMN_TourRef = new ModelColumn<>(I_CT_Tour.class, "TourRef", null);
	String COLUMNNAME_TourRef = "TourRef";

	/**
	 * Set Tour start.
	 * Time at which the tour was started according to Connect-Transport.
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setTourStart (@Nullable java.sql.Timestamp TourStart);

	/**
	 * Get Tour start.
	 * Time at which the tour was started according to Connect-Transport.
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.sql.Timestamp getTourStart();

	ModelColumn<I_CT_Tour, Object> COLUMN_TourStart = new ModelColumn<>(I_CT_Tour.class, "TourStart", null);
	String COLUMNNAME_TourStart = "TourStart";

	/**
	 * Get Updated.
	 * Date this record was updated
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	java.sql.Timestamp getUpdated();

	ModelColumn<I_CT_Tour, Object> COLUMN_Updated = new ModelColumn<>(I_CT_Tour.class, "Updated", null);
	String COLUMNNAME_Updated = "Updated";

	/**
	 * Get Updated By.
	 * User who updated this records
	 *
	 * <br>Type: Table
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getUpdatedBy();

	String COLUMNNAME_UpdatedBy = "UpdatedBy";
}
