package com.bocktom.schwarzmarkt;

import com.bocktom.schwarzmarkt.util.DBStatementBuilder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Runs the deposit repair against a real SQLite database built from the plugin's own
 * create scripts. Before the fix a player auction stored its minimum bid as deposit.
 */
class PlayerAuctionDepositRepairTest {

	private static final String REPAIR = "sql/fix/repair_player_auction_deposits.sql";
	private static final String ITEM = "{DataVersion:5023,count:1,id:\"minecraft:diamond\"}";

	@TempDir
	Path tempDir;

	private String url;

	@BeforeEach
	void createDatabase() throws Exception {
		url = "jdbc:sqlite:" + tempDir.resolve("schwarzmarkt.db").toAbsolutePath();
		try (Connection con = connect()) {
			new DBStatementBuilder(con, "sql/v4/create_player_items.sql").executeUpdate();
			new DBStatementBuilder(con, "sql/v4/create_player_auctions.sql").executeUpdate();
		}
	}

	@Test
	void copiesTheDepositTheOwnerPaidOverTheMinimumBid() throws Exception {
		try (Connection con = connect()) {
			int itemId = insertListing(con, 100, 1000);
			int auctionId = insertAuction(con, itemId, 1000, 1000);

			assertEquals(1, repair(con));
			assertEquals(100, deposit(con, auctionId));
		}
	}

	@Test
	void leavesCorrectAuctionsAloneAndChangesNothingTheSecondTime() throws Exception {
		try (Connection con = connect()) {
			int correct = insertAuction(con, insertListing(con, 100, 500), 500, 100);
			int wrong = insertAuction(con, insertListing(con, 100, 40), 40, 40);

			assertEquals(1, repair(con));
			assertEquals(0, repair(con));
			assertEquals(100, deposit(con, correct));
			assertEquals(100, deposit(con, wrong));
		}
	}

	@Test
	void keepsTheStoredValueWhenTheListingIsGone() throws Exception {
		try (Connection con = connect()) {
			int auctionId = insertAuction(con, 999, 1000, 1000);

			assertEquals(0, repair(con));
			assertEquals(1000, deposit(con, auctionId));
		}
	}

	private Connection connect() throws SQLException {
		return DriverManager.getConnection(url);
	}

	private int repair(Connection con) throws Exception {
		return new DBStatementBuilder(con, REPAIR).executeUpdate();
	}

	private int insertListing(Connection con, int deposit, int minBid) throws SQLException {
		try (PreparedStatement st = con.prepareStatement(
				"INSERT INTO player_items (owner_uuid, owner_name, item_data, deposit, min_bid) VALUES (?, 'Seller', ?, ?, ?) RETURNING id")) {
			st.setBytes(1, "00000000-0000-0000-0000-000000000001".getBytes());
			st.setString(2, ITEM);
			st.setInt(3, deposit);
			st.setInt(4, minBid);
			try (ResultSet set = st.executeQuery()) {
				set.next();
				return set.getInt(1);
			}
		}
	}

	private int insertAuction(Connection con, int itemId, int minBid, int deposit) throws SQLException {
		try (PreparedStatement st = con.prepareStatement(
				"INSERT INTO player_auctions (item_id, item_data, owner_uuid, owner_name, min_bid, deposit) VALUES (?, ?, ?, 'Seller', ?, ?) RETURNING id")) {
			st.setInt(1, itemId);
			st.setString(2, ITEM);
			st.setBytes(3, "00000000-0000-0000-0000-000000000001".getBytes());
			st.setInt(4, minBid);
			st.setInt(5, deposit);
			try (ResultSet set = st.executeQuery()) {
				set.next();
				return set.getInt(1);
			}
		}
	}

	private int deposit(Connection con, int auctionId) throws SQLException {
		try (PreparedStatement st = con.prepareStatement("SELECT deposit FROM player_auctions WHERE id = ?")) {
			st.setInt(1, auctionId);
			try (ResultSet set = st.executeQuery()) {
				set.next();
				return set.getInt(1);
			}
		}
	}
}
