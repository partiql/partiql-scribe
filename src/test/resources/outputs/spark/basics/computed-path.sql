--#[computed-path-00]
SELECT `get`(`T`.`array`, 1) AS `v` FROM `default`.`T` AS `T`;

--#[computed-path-01]
SELECT `get`(`SPLIT`(`T`.`c`, '\\|'), 1) AS `v` FROM `default`.`T` AS `T`;

--#[computed-path-02]
SELECT `get`(CASE WHEN `T`.`a` THEN `T`.`array` ELSE `T`.`array` END, 0) AS `v` FROM `default`.`T` AS `T`;

--#[computed-path-03]
SELECT `get`(COALESCE(`T`.`array`, ARRAY(1)), 0) AS `v` FROM `default`.`T` AS `T`;

--#[computed-path-04]
SELECT `get`(ARRAY(1, 2, 3), 1) AS `v` FROM `default`.`T` AS `T`;

--#[computed-path-05]
SELECT `T`.`c` FROM `default`.`T` AS `T` WHERE `get`(`SPLIT`(`T`.`c`, '\\|'), 0) = 'a';

--#[computed-path-06]
SELECT `T`.`c` FROM `default`.`T` AS `T` ORDER BY `get`(`SPLIT`(`T`.`c`, '\\|'), 0) ASC NULLS LAST;

--#[computed-path-07]
SELECT `get`(`SPLIT`(`T`.`c`, '\\|'), 0) AS `k`, `count`(1) AS `n` FROM `default`.`T` AS `T` GROUP BY `get`(`SPLIT`(`T`.`c`, '\\|'), 0);

--#[computed-path-08]
SELECT `get`(`SPLIT`(`T`.`c`, '\\|'), 0) AS `k` FROM `default`.`T` AS `T` GROUP BY `T`.`c`;

--#[computed-path-09]
SELECT `max`(`get`(`SPLIT`(`T`.`c`, '\\|'), 0)) AS `m` FROM `default`.`T` AS `T`;

--#[computed-path-10]
SELECT `t1`.`b` FROM `default`.`T` AS `t1` INNER JOIN `default`.`T` AS `t2` ON `get`(`SPLIT`(`t2`.`c`, '\\|'), 0) = `t1`.`c`;

--#[computed-path-11]
SELECT `get`(`SPLIT`(`get`(`SPLIT`(`T`.`c`, '\\|'), 0), ','), 1) AS `v` FROM `default`.`T` AS `T`;

--#[computed-path-12]
SELECT `get`(ARRAY(NAMED_STRUCT('k', `T`.`b`)), 0).`k` AS `v` FROM `default`.`T` AS `T`;

--#[computed-path-13]
SELECT `upper`(`get`(`SPLIT`(`T`.`c`, '\\|'), 0)) AS `v` FROM `default`.`T` AS `T`;

--#[computed-path-14]
SELECT `x`.`v` FROM (SELECT `get`(`SPLIT`(`T`.`c`, '\\|'), 0) AS `v` FROM `default`.`T` AS `T`) AS `x`;

--#[computed-path-15]
SELECT `get`(`SPLIT`(`T`.`c`, '\\|'), -1) AS `v` FROM `default`.`T` AS `T`;

--#[computed-path-16]
SELECT `get`(`SPLIT`(`T`.`c`, '\\|'), `T`.`b`) AS `v` FROM `default`.`T` AS `T`;

--#[computed-path-17]
SELECT `get`(`SPLIT`(`t1`.`c` || `t2`.`c`, '\\|'), 0) AS `v` FROM `default`.`T` AS `t1` INNER JOIN `default`.`T` AS `t2` ON true;

--#[computed-path-18]
SELECT `t1`.`b` FROM `default`.`T` AS `t1` WHERE EXISTS (SELECT 1 AS `_1` FROM `default`.`T` AS `t2` WHERE `get`(`SPLIT`(`t1`.`c`, '\\|'), 0) = `t2`.`c`);

--#[computed-path-19]
SELECT `get`(ARRAY(1, 2), 0) AS `v`, `count`(1) AS `n` FROM `default`.`T` AS `T`;

--#[computed-path-20]
SELECT `T`.`b`, `max`(`get`(`SPLIT`(`get`(`SPLIT`(`T`.`c`, '\\|'), 0), ','), 0)) AS `m` FROM `default`.`T` AS `T` GROUP BY `T`.`b`;

--#[computed-path-21]
SELECT `max`(`get`(`SPLIT`(`get`(`SPLIT`(`T`.`c`, '\\|'), 0), ','), 0)) AS `m` FROM `default`.`T` AS `T`;

--#[computed-path-22]
SELECT `T`.`c` FROM `default`.`T` AS `T` GROUP BY `T`.`c` HAVING `get`(`SPLIT`(`T`.`c`, '\\|'), 0) = 'a';

--#[computed-path-23]
SELECT `get`(COALESCE(`t2`.`array`, ARRAY(1)), 0) AS `v` FROM `default`.`T` AS `t1` LEFT JOIN `default`.`T` AS `t2` ON `t1`.`b` = `t2`.`b`;

--#[computed-path-24]
SELECT `get`(ARRAY(1, 2), 0) AS `v` FROM `default`.`T` AS `t1` LEFT JOIN `default`.`T` AS `t2` ON `t1`.`b` = `t2`.`b`;

--#[computed-path-25]
SELECT `t1`.`b` FROM `default`.`T` AS `t1` LEFT JOIN `default`.`T` AS `t2` ON `get`(`SPLIT`(`t2`.`c`, '\\|'), 0) = `t1`.`c`;

--#[computed-path-26]
SELECT `get`(ARRAY(`max`(`T`.`b`)), 0) AS `v` FROM `default`.`T` AS `T`;

--#[computed-path-27]
SELECT `get`(`SPLIT`(LAG(`T`.`c`, 1, NULL) RESPECT NULLS OVER (ORDER BY `T`.`b` ASC NULLS LAST), '\\|'), 0) AS `v` FROM `default`.`T` AS `T`;

--#[computed-path-28]
SELECT `get`(`SPLIT`((SELECT `max`(`t2`.`c`) AS `_1` FROM `default`.`T` AS `t2`), '\\|'), 0) AS `v` FROM `default`.`T` AS `T`;

--#[computed-path-29]
SELECT `get`(ARRAY(`n`.`field_x`), 0) AS `v` FROM `default`.`EXCLUDE_T_NESTED_LIST` AS `e` LATERAL VIEW `EXPLODE`(`e`.`a`) `_n` AS `n`;
