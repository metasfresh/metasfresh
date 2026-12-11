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

//	/** AD_Table_ID=542661 */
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
	 * Set CT driver e-mail.
	 * E-mail address of the driver according to Connect-Transport.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setCT_DriverEMail (@Nullable java.lang.String CT_DriverEMail);

	/**
	 * Get CT driver e-mail.
	 * E-mail address of the driver according to Connect-Transport.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.lang.String getCT_DriverEMail();

	ModelColumn<I_CT_Tour, Object> COLUMN_CT_DriverEMail = new ModelColumn<>(I_CT_Tour.class, "CT_DriverEMail", null);
	String COLUMNNAME_CT_DriverEMail = "CT_DriverEMail";

	/**
	 * Set CT driver.
	 * Name of the driver according to Connect-Transport.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setCT_DriverName (@Nullable java.lang.String CT_DriverName);

	/**
	 * Get CT driver.
	 * Name of the driver according to Connect-Transport.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.lang.String getCT_DriverName();

	ModelColumn<I_CT_Tour, Object> COLUMN_CT_DriverName = new ModelColumn<>(I_CT_Tour.class, "CT_DriverName", null);
	String COLUMNNAME_CT_DriverName = "CT_DriverName";

	/**
	 * Set CT tour.
	 * Tour as reported by Connect-Transport for a tour instance.
	 *
	 * <br>Type: ID
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setCT_Tour_ID (int CT_Tour_ID);

	/**
	 * Get CT tour.
	 * Tour as reported by Connect-Transport for a tour instance.
	 *
	 * <br>Type: ID
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getCT_Tour_ID();

	ModelColumn<I_CT_Tour, Object> COLUMN_CT_Tour_ID = new ModelColumn<>(I_CT_Tour.class, "CT_Tour_ID", null);
	String COLUMNNAME_CT_Tour_ID = "CT_Tour_ID";

	/**
	 * Set CT tour reference.
	 * Reference of the tour in Connect-Transport.
	 *
	 * <br>Type: String
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setCT_TourRef (java.lang.String CT_TourRef);

	/**
	 * Get CT tour reference.
	 * Reference of the tour in Connect-Transport.
	 *
	 * <br>Type: String
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	java.lang.String getCT_TourRef();

	ModelColumn<I_CT_Tour, Object> COLUMN_CT_TourRef = new ModelColumn<>(I_CT_Tour.class, "CT_TourRef", null);
	String COLUMNNAME_CT_TourRef = "CT_TourRef";

	/**
	 * Set CT tour start.
	 * Start time of the tour according to Connect-Transport.
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setCT_TourStart (@Nullable java.sql.Timestamp CT_TourStart);

	/**
	 * Get CT tour start.
	 * Start time of the tour according to Connect-Transport.
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.sql.Timestamp getCT_TourStart();

	ModelColumn<I_CT_Tour, Object> COLUMN_CT_TourStart = new ModelColumn<>(I_CT_Tour.class, "CT_TourStart", null);
	String COLUMNNAME_CT_TourStart = "CT_TourStart";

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
	 * Set Transportation Order.
	 *
	 * <br>Type: TableDir
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setM_ShipperTransportation_ID (int M_ShipperTransportation_ID);

	/**
	 * Get Transportation Order.
	 *
	 * <br>Type: TableDir
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	int getM_ShipperTransportation_ID();

	ModelColumn<I_CT_Tour, Object> COLUMN_M_ShipperTransportation_ID = new ModelColumn<>(I_CT_Tour.class, "M_ShipperTransportation_ID", null);
	String COLUMNNAME_M_ShipperTransportation_ID = "M_ShipperTransportation_ID";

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
