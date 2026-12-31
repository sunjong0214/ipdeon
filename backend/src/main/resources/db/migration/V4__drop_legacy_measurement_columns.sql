-- Run only after the V3 cutover has been validated and legacy writers are retired.
ALTER TABLE clothes
    DROP COLUMN length_cm,
    DROP COLUMN hem_width_cm,
    DROP COLUMN shoulder_width_cm,
    DROP COLUMN chest_width_cm,
    DROP COLUMN sleeve_length_cm,
    DROP COLUMN armhole_cm,
    DROP COLUMN waist_width_cm,
    DROP COLUMN hip_width_cm,
    DROP COLUMN thigh_width_cm,
    DROP COLUMN rise_cm;

ALTER TABLE product_sizes
    DROP COLUMN length_cm,
    DROP COLUMN hem_width_cm,
    DROP COLUMN shoulder_width_cm,
    DROP COLUMN chest_width_cm,
    DROP COLUMN sleeve_length_cm,
    DROP COLUMN armhole_cm,
    DROP COLUMN waist_width_cm,
    DROP COLUMN hip_width_cm,
    DROP COLUMN thigh_width_cm,
    DROP COLUMN rise_cm;
