package de.metas.connecttransport.model;

import javax.annotation.Nullable;
import org.adempiere.model.ModelColumn;

/** Generated Interface for CT_TourLabel
 *  @author metasfresh (generated) 
 */
@SuppressWarnings("unused")
public interface I_CT_TourLabel 
{

	String Table_Name = "CT_TourLabel";

//	/** AD_Table_ID=542669 */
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
	 * Set Orderline.
	 *
	 * <br>Type: Search
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setC_OrderLine_ID (int C_OrderLine_ID);

	/**
	 * Get Orderline.
	 *
	 * <br>Type: Search
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getC_OrderLine_ID();

	ModelColumn<I_CT_TourLabel, org.compiere.model.I_C_OrderLine> COLUMN_C_OrderLine_ID = new ModelColumn<>(I_CT_TourLabel.class, "C_OrderLine_ID", org.compiere.model.I_C_OrderLine.class);
	String COLUMNNAME_C_OrderLine_ID = "C_OrderLine_ID";

	/**
	 * Get Created.
	 * Date this record was created
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	java.sql.Timestamp getCreated();

	ModelColumn<I_CT_TourLabel, Object> COLUMN_Created = new ModelColumn<>(I_CT_TourLabel.class, "Created", null);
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
	 * Set Last printed at.
	 * Time the label was last printed.
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setCT_LastPrintedAt (@Nullable java.sql.Timestamp CT_LastPrintedAt);

	/**
	 * Get Last printed at.
	 * Time the label was last printed.
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.sql.Timestamp getCT_LastPrintedAt();

	ModelColumn<I_CT_TourLabel, Object> COLUMN_CT_LastPrintedAt = new ModelColumn<>(I_CT_TourLabel.class, "CT_LastPrintedAt", null);
	String COLUMNNAME_CT_LastPrintedAt = "CT_LastPrintedAt";

	/**
	 * Set Piece no..
	 * Number of the piece within the order line of the delivery planning (1, 2, …).
	 *
	 * <br>Type: Integer
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setCT_PieceNo (int CT_PieceNo);

	/**
	 * Get Piece no..
	 * Number of the piece within the order line of the delivery planning (1, 2, …).
	 *
	 * <br>Type: Integer
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getCT_PieceNo();

	ModelColumn<I_CT_TourLabel, Object> COLUMN_CT_PieceNo = new ModelColumn<>(I_CT_TourLabel.class, "CT_PieceNo", null);
	String COLUMNNAME_CT_PieceNo = "CT_PieceNo";

	/**
	 * Set Print count.
	 * How often the label was printed.
	 *
	 * <br>Type: Integer
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setCT_PrintCount (int CT_PrintCount);

	/**
	 * Get Print count.
	 * How often the label was printed.
	 *
	 * <br>Type: Integer
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getCT_PrintCount();

	ModelColumn<I_CT_TourLabel, Object> COLUMN_CT_PrintCount = new ModelColumn<>(I_CT_TourLabel.class, "CT_PrintCount", null);
	String COLUMNNAME_CT_PrintCount = "CT_PrintCount";

	/**
	 * Set CT tour label.
	 * Label of one piece for the Connect-Transport tour.
	 *
	 * <br>Type: ID
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setCT_TourLabel_ID (int CT_TourLabel_ID);

	/**
	 * Get CT tour label.
	 * Label of one piece for the Connect-Transport tour.
	 *
	 * <br>Type: ID
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getCT_TourLabel_ID();

	ModelColumn<I_CT_TourLabel, Object> COLUMN_CT_TourLabel_ID = new ModelColumn<>(I_CT_TourLabel.class, "CT_TourLabel_ID", null);
	String COLUMNNAME_CT_TourLabel_ID = "CT_TourLabel_ID";

	/**
	 * Set Document No.
	 * Document sequence number of the document
	 *
	 * <br>Type: String
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setDocumentNo (java.lang.String DocumentNo);

	/**
	 * Get Document No.
	 * Document sequence number of the document
	 *
	 * <br>Type: String
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	java.lang.String getDocumentNo();

	ModelColumn<I_CT_TourLabel, Object> COLUMN_DocumentNo = new ModelColumn<>(I_CT_TourLabel.class, "DocumentNo", null);
	String COLUMNNAME_DocumentNo = "DocumentNo";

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

	ModelColumn<I_CT_TourLabel, Object> COLUMN_IsActive = new ModelColumn<>(I_CT_TourLabel.class, "IsActive", null);
	String COLUMNNAME_IsActive = "IsActive";

	/**
	 * Set Delivery Planning.
	 *
	 * <br>Type: Search
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setM_Delivery_Planning_ID (int M_Delivery_Planning_ID);

	/**
	 * Get Delivery Planning.
	 *
	 * <br>Type: Search
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getM_Delivery_Planning_ID();

	ModelColumn<I_CT_TourLabel, org.compiere.model.I_M_Delivery_Planning> COLUMN_M_Delivery_Planning_ID = new ModelColumn<>(I_CT_TourLabel.class, "M_Delivery_Planning_ID", org.compiere.model.I_M_Delivery_Planning.class);
	String COLUMNNAME_M_Delivery_Planning_ID = "M_Delivery_Planning_ID";

	/**
	 * Get Updated.
	 * Date this record was updated
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	java.sql.Timestamp getUpdated();

	ModelColumn<I_CT_TourLabel, Object> COLUMN_Updated = new ModelColumn<>(I_CT_TourLabel.class, "Updated", null);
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
