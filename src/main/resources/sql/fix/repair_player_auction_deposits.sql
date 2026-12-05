-- Player auctions used to store the minimum bid as their deposit. Copies the deposit the
-- owner actually paid over from the listing. Rows that already match are left alone, so
-- once every running auction is correct this changes nothing.
UPDATE player_auctions
SET deposit = (SELECT player_items.deposit FROM player_items WHERE player_items.id = player_auctions.item_id)
WHERE EXISTS (
    SELECT 1 FROM player_items
    WHERE player_items.id = player_auctions.item_id
      AND player_items.deposit <> player_auctions.deposit
);
