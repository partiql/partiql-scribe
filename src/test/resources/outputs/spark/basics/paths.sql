-- ----------------------------------------
--  Spark Path Navigation (+SFW)
-- ----------------------------------------

--#[paths-sfw-00]
-- tuple navigation
SELECT `t`.`x`.`y` AS `v` FROM `default`.`T` AS `t`;

--#[paths-sfw-01]
-- array navigation with literal
SELECT `t`.`x`[0] AS `v` FROM `default`.`T` AS `t`;

--#[paths-sfw-02]
-- tuple navigation with array notation (1)
SELECT `t`.`x`.`y` AS `v` FROM `default`.`T` AS `t`;

--#[paths-sfw-03]
-- tuple navigation with array notation (2)
SELECT `t`.`x`.`y` AS `v` FROM `default`.`T` AS `t`;

-- #[paths-sfw-04]
-- Spark path step must an identifier, e.g. `x`.`y`
-- SELECT `t`.`x`[CAST(`t`.`z` AS STRING)] AS `v` FROM `default`.`T` AS `t`;

-- ----------------------------------------
--  Composition of Navigation (5 choose 3)
-- ----------------------------------------

--#[paths-sfw-05]
SELECT `t`.`x`.`y`[0].`y` AS `v` FROM `default`.`T` AS `t`;

--#[paths-sfw-06]
SELECT `t`.`x`.`y`[0].`y` AS `v` FROM `default`.`T` AS `t`;

-- #[paths-sfw-07]
-- Spark path step must an identifier, e.g. `x`.`y`
-- SELECT `t`.`x`.`y`[0][CAST(`t`.`z` AS STRING)] AS `v` FROM `default`.`T` AS `t`;

--#[paths-sfw-08]
SELECT `t`.`x`.`y`.`y`.`y` AS `v` FROM `default`.`T` AS `t`;

-- #[paths-sfw-09]
-- Spark path step must an identifier, e.g. `x`.`y`
-- SELECT `t`.`x`.`y`.`y`[CAST(`t`.`z` AS STRING)] AS `v` FROM `default`.`T` AS `t`;

-- #[paths-sfw-10]
-- Spark path step must an identifier, e.g. `x`.`y`
-- SELECT `t`.`x`.`y`.`y`[CAST(`t`.`z` AS STRING)] AS `v` FROM `default`.`T` AS `t`;

--#[paths-sfw-11]
SELECT `t`.`x`[0].`y`.`y` AS `v` FROM `default`.`T` AS `t`;

-- #[paths-sfw-12]
-- Spark path step must an identifier, e.g. `x`.`y`
-- SELECT `t`.`x`[0].`y`[CAST(`t`.`z` AS STRING)] AS `v` FROM `default`.`T` AS `t`;

-- #[paths-sfw-13]
-- Spark path step must an identifier, e.g. `x`.`y`
-- SELECT `t`.`x`[0].`y`[CAST(`t`.`z` AS STRING)] AS `v` FROM `default`.`T` AS `t`;

-- #[paths-sfw-14]
-- Spark path step must an identifier, e.g. `x`.`y`
-- SELECT `t`.`x`.`y`.`y`[CAST(`t`.`z` AS STRING)] AS `v` FROM `default`.`T` AS `t`;

-- ----------------------------------------
--  Array Navigation with Expressions
-- ----------------------------------------

--#[paths-sfw-15]
SELECT `t`.`x`[0 + 1] AS `v` FROM `default`.`T` AS `t`;

--#[paths-sfw-24]
SELECT `get`(`t`.`array`, `t`.`b`) AS `v` FROM `default`.`T` AS `t`;

--#[paths-sfw-25]
SELECT `get`(`t`.`array`, `t`.`b` + 1) AS `v` FROM `default`.`T` AS `t`;

--#[paths-sfw-26]
SELECT `get`(`t`.`array`, -1) AS `v` FROM `default`.`T` AS `t`;

--#[paths-sfw-27]
SELECT `get`(`t`.`array`, 9223372036854775807) AS `v` FROM `default`.`T` AS `t`;

--#[paths-sfw-28]
SELECT NAMED_STRUCT('a', 1, 'b', `t`.`b`).`a` AS `v` FROM `default`.`T` AS `t`;

--#[paths-sfw-29]
SELECT NAMED_STRUCT('a', 1, 'b', `t`.`b`).`b` AS `v` FROM `default`.`T` AS `t`;

--#[paths-sfw-30]
SELECT `t`.`x`.`y` AS `v` FROM `default`.`T` AS `t`;

--#[paths-sfw-31]
SELECT `t`.`x`.`y` AS `v` FROM `default`.`T` AS `t`;

--#[paths-sfw-32]
SELECT `get`(`get`(`t`.`a`, 0).`nested_list`, 0) AS `v` FROM `default`.`EXCLUDE_T_NESTED_LIST` AS `t`;

-- Literal array index in ORDER BY
--#[paths-sfw-33]
SELECT `t`.`a` FROM `default`.`T` AS `t` ORDER BY `get`(`t`.`array`, 0) ASC NULLS LAST;

-- Non-literal array index in ORDER BY
--#[paths-sfw-34]
SELECT `t`.`a` FROM `default`.`T` AS `t` ORDER BY `get`(`t`.`array`, `t`.`b`) ASC NULLS LAST;
