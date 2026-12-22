INSERT INTO formation_machine (code) VALUES
    ('FRM-01'),
    ('FRM-02'),
    ('FRM-03'),
    ('FRM-04')
ON CONFLICT (code) DO NOTHING;
