CREATE TABLE IF NOT EXISTS platform_section_controls (
    section_key VARCHAR(50) PRIMARY KEY,
    label VARCHAR(100) NOT NULL,
    description TEXT,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_by VARCHAR(255)
);

INSERT INTO platform_section_controls (section_key, label, description, enabled, updated_by)
VALUES
    ('explore', 'Explore', 'Explore companies, startups, and market opportunities', TRUE, 'SYSTEM'),
    ('venture', 'Venture', 'Venture deals, startup fundraising, and pitch rooms', TRUE, 'SYSTEM'),
    ('market', 'Market', 'Live NSE/BSE stock markets, charts, and trading wallet', TRUE, 'SYSTEM'),
    ('holding', 'Holding', 'Portfolio holdings, stock positions, and order history', TRUE, 'SYSTEM'),
    ('community', 'Community', 'Founder and investor community feed, hubs, and discussions', TRUE, 'SYSTEM')
ON CONFLICT (section_key) DO NOTHING;
