-- Align with `users.email VARCHAR(255)`: a valid email longer than 50 characters
-- previously failed at token persistence with a 500 instead of sending a link.
ALTER TABLE one_time_tokens MODIFY username VARCHAR(255) NOT NULL;
