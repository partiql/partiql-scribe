--#[in-00]
SELECT `T`.`a` AS `a`, `T`.`b` AS `b`, `T`.`c` AS `c`, `T`.`d` AS `d`, `T`.`x` AS `x`, `T`.`array` AS `array`, `T`.`z` AS `z`, `T`.`v` AS `v`, `T`.`timestamp_1` AS `timestamp_1`, `T`.`timestamp_2` AS `timestamp_2` FROM `default`.`T` AS `T` WHERE `T`.`b` IN (1, 2);

--#[in-01]
SELECT `T`.`a` AS `a`, `T`.`b` AS `b`, `T`.`c` AS `c`, `T`.`d` AS `d`, `T`.`x` AS `x`, `T`.`array` AS `array`, `T`.`z` AS `z`, `T`.`v` AS `v`, `T`.`timestamp_1` AS `timestamp_1`, `T`.`timestamp_2` AS `timestamp_2` FROM `default`.`T` AS `T` WHERE `T`.`b` IN (1, 2);

--#[in-02]
SELECT `T`.`a` AS `a`, `T`.`b` AS `b`, `T`.`c` AS `c`, `T`.`d` AS `d`, `T`.`x` AS `x`, `T`.`array` AS `array`, `T`.`z` AS `z`, `T`.`v` AS `v`, `T`.`timestamp_1` AS `timestamp_1`, `T`.`timestamp_2` AS `timestamp_2` FROM `default`.`T` AS `T` WHERE `T`.`b` IN (1, 2);

--#[in-03]
SELECT `T`.`a` AS `a`, `T`.`b` AS `b`, `T`.`c` AS `c`, `T`.`d` AS `d`, `T`.`x` AS `x`, `T`.`array` AS `array`, `T`.`z` AS `z`, `T`.`v` AS `v`, `T`.`timestamp_1` AS `timestamp_1`, `T`.`timestamp_2` AS `timestamp_2` FROM `default`.`T` AS `T` WHERE `T`.`b` NOT IN (1, 2);

--#[in-04]
SELECT `T`.`a` AS `a`, `T`.`b` AS `b`, `T`.`c` AS `c`, `T`.`d` AS `d`, `T`.`x` AS `x`, `T`.`array` AS `array`, `T`.`z` AS `z`, `T`.`v` AS `v`, `T`.`timestamp_1` AS `timestamp_1`, `T`.`timestamp_2` AS `timestamp_2` FROM `default`.`T` AS `T` WHERE `T`.`b` NOT IN (1, 2);

--#[in-05]
SELECT `T`.`a` AS `a`, `T`.`b` AS `b`, `T`.`c` AS `c`, `T`.`d` AS `d`, `T`.`x` AS `x`, `T`.`array` AS `array`, `T`.`z` AS `z`, `T`.`v` AS `v`, `T`.`timestamp_1` AS `timestamp_1`, `T`.`timestamp_2` AS `timestamp_2` FROM `default`.`T` AS `T` WHERE `T`.`b` NOT IN (1, 2);

--#[in-06]
SELECT `T`.`a` AS `a`, `T`.`b` AS `b`, `T`.`c` AS `c`, `T`.`d` AS `d`, `T`.`x` AS `x`, `T`.`array` AS `array`, `T`.`z` AS `z`, `T`.`v` AS `v`, `T`.`timestamp_1` AS `timestamp_1`, `T`.`timestamp_2` AS `timestamp_2` FROM `default`.`T` AS `T` WHERE (`T`.`b`, `T`.`c`) IN ((1, 'hello'), (2, 'world'));

--#[in-07]
SELECT `T`.`a` AS `a`, `T`.`b` AS `b`, `T`.`c` AS `c`, `T`.`d` AS `d`, `T`.`x` AS `x`, `T`.`array` AS `array`, `T`.`z` AS `z`, `T`.`v` AS `v`, `T`.`timestamp_1` AS `timestamp_1`, `T`.`timestamp_2` AS `timestamp_2` FROM `default`.`T` AS `T` WHERE (`T`.`b`, `T`.`c`) NOT IN ((1, 'hello'), (2, 'world'));


--#[in-08]
SELECT `T`.`a` AS `a`, `T`.`b` AS `b`, `T`.`c` AS `c`, `T`.`d` AS `d`, `T`.`x` AS `x`, `T`.`array` AS `array`, `T`.`z` AS `z`, `T`.`v` AS `v`, `T`.`timestamp_1` AS `timestamp_1`, `T`.`timestamp_2` AS `timestamp_2` FROM `default`.`T` AS `T` WHERE CASE WHEN `size`(`T`.`array`) = 0 THEN false ELSE `array_contains`(`T`.`array`, `T`.`b`) END;

--#[in-09]
SELECT `T`.`a` AS `a`, `T`.`b` AS `b`, `T`.`c` AS `c`, `T`.`d` AS `d`, `T`.`x` AS `x`, `T`.`array` AS `array`, `T`.`z` AS `z`, `T`.`v` AS `v`, `T`.`timestamp_1` AS `timestamp_1`, `T`.`timestamp_2` AS `timestamp_2` FROM `default`.`T` AS `T` WHERE NOT (CASE WHEN `size`(`T`.`array`) = 0 THEN false ELSE `array_contains`(`T`.`array`, `T`.`b`) END);

--#[in-10]
SELECT `T`.`a` AS `a`, `T`.`b` AS `b`, `T`.`c` AS `c`, `T`.`d` AS `d`, `T`.`x` AS `x`, `T`.`array` AS `array`, `T`.`z` AS `z`, `T`.`v` AS `v`, `T`.`timestamp_1` AS `timestamp_1`, `T`.`timestamp_2` AS `timestamp_2` FROM `default`.`T` AS `T` WHERE `T`.`b` IN (SELECT `T`.`b` AS `b` FROM `default`.`T` AS `T`);

--#[in-11]
SELECT `T`.`a` AS `a`, `T`.`b` AS `b`, `T`.`c` AS `c`, `T`.`d` AS `d`, `T`.`x` AS `x`, `T`.`array` AS `array`, `T`.`z` AS `z`, `T`.`v` AS `v`, `T`.`timestamp_1` AS `timestamp_1`, `T`.`timestamp_2` AS `timestamp_2` FROM `default`.`T` AS `T` WHERE `T`.`b` NOT IN (SELECT `T`.`b` AS `b` FROM `default`.`T` AS `T`);

--#[in-12]
SELECT `T`.`b` IN (1, NULL) AS `r` FROM `default`.`T` AS `T`;

--#[in-13]
SELECT `T`.`b` NOT IN (1, NULL) AS `r` FROM `default`.`T` AS `T`;

--#[in-16]
SELECT `T`.`b` AS `b`, NOT (false) AS `r` FROM `default`.`T` AS `T`;

--#[in-17]
SELECT `T`.`b` AS `b`, NOT (CASE WHEN `size`(`T`.`array`) = 0 THEN false ELSE `array_contains`(`T`.`array`, CAST(NULL AS INT)) END) AS `r` FROM `default`.`T` AS `T`;

--#[in-18]
SELECT `T`.`b` AS `b`, CASE WHEN `size`(`T`.`array`) = 0 THEN false ELSE `array_contains`(`T`.`array`, `T`.`b`) END AS `r` FROM `default`.`T` AS `T` WHERE `T`.`b` > 0;

--#[in-19]
SELECT `t1`.`b` AS `b`, CASE WHEN `size`(`t1`.`array`) = 0 THEN false ELSE `array_contains`(`t1`.`array`, `t1`.`b`) END AS `r`, `t2`.`a` AS `a` FROM `default`.`T` AS `t1` INNER JOIN `default`.`T` AS `t2` ON true;

--#[in-20]
SELECT CASE WHEN `size`(`x`.`array`) = 0 THEN false ELSE `array_contains`(`x`.`array`, `x`.`b`) END AS `r` FROM (SELECT `T`.`a` AS `a`, `T`.`b` AS `b`, `T`.`c` AS `c`, `T`.`d` AS `d`, `T`.`x` AS `x`, `T`.`array` AS `array`, `T`.`z` AS `z`, `T`.`v` AS `v`, `T`.`timestamp_1` AS `timestamp_1`, `T`.`timestamp_2` AS `timestamp_2` FROM `default`.`T` AS `T`) AS `x`;

--#[in-21]
(SELECT CASE WHEN `size`(`T`.`array`) = 0 THEN false ELSE `array_contains`(`T`.`array`, `T`.`b`) END AS `r` FROM `default`.`T` AS `T`) UNION ALL (SELECT CASE WHEN `size`(`T`.`array`) = 0 THEN false ELSE `array_contains`(`T`.`array`, `T`.`b`) END AS `r` FROM `default`.`T` AS `T`);

--#[in-22]
SELECT `T`.`b` AS `b`, `count`(1) AS `n`, CASE WHEN `size`(`T`.`array`) = 0 THEN false ELSE `array_contains`(`T`.`array`, `T`.`b`) END AS `r` FROM `default`.`T` AS `T` GROUP BY `T`.`b`, `T`.`array`;

--#[in-23]
SELECT `T`.`b` AS `b` FROM `default`.`T` AS `T` ORDER BY CASE WHEN `size`(`T`.`array`) = 0 THEN false ELSE `array_contains`(`T`.`array`, `T`.`b`) END ASC NULLS LAST;

--#[in-24]
SELECT CASE WHEN `size`(COALESCE(`T`.`array`, `T`.`array`)) = 0 THEN false ELSE `array_contains`(COALESCE(`T`.`array`, `T`.`array`), `T`.`b`) END AS `r` FROM `default`.`T` AS `T`;

--#[in-25]
SELECT CASE WHEN `size`(CASE WHEN CASE WHEN `size`(`T`.`array`) = 0 THEN false ELSE `array_contains`(`T`.`array`, `T`.`b`) END THEN `T`.`array` ELSE `T`.`array` END) = 0 THEN false ELSE `array_contains`(CASE WHEN CASE WHEN `size`(`T`.`array`) = 0 THEN false ELSE `array_contains`(`T`.`array`, `T`.`b`) END THEN `T`.`array` ELSE `T`.`array` END, `T`.`b`) END AS `r` FROM `default`.`T` AS `T`;
