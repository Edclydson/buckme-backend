-- Match users.full_name: longer names were accepted at sign-up and then failed on the card insert.
ALTER TABLE virtual_cards ALTER COLUMN holder_name SET DATA TYPE VARCHAR(120);
