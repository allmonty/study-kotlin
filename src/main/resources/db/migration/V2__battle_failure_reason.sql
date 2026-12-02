-- Only FAILED battles have a reason; the sealed BattleState makes that a type rule, this column stores it.
ALTER TABLE battles ADD COLUMN failure_reason text;
