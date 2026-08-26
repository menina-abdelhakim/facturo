-- Comptes de démonstration. Les empreintes sont des hachages bcrypt (coût 10)
-- du mot de passe « demo1234 » : le mot de passe en clair n'existe nulle part,
-- pas même dans l'historique git.
INSERT INTO app_user (email, password_hash, full_name, role)
VALUES
    ('admin@facturo.dev', '$2b$10$.ujbu7dZJTOOnUoh/9NRS.4vQa3A25zqXPV9CFt.CyybQRAS7WG9.', 'Nadia Bensalem', 'ADMIN'),
    ('user@facturo.dev',  '$2b$10$2VVHj2iV81dj./3t9yJzfOCjaDeQvmuf7qdYk9/ADI5TreC6VAN1i', 'Marc Lefèvre',   'USER');
