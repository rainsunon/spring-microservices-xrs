import React from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useAuth } from '../../hooks/useAuth';
import { useCart } from '../../hooks/useCart';

const Header = () => {
  const { user, logout, isAuthenticated } = useAuth();
  const { getCartItemsCount } = useCart();
  const navigate = useNavigate();

  const handleLogout = () => {
    logout();
    navigate('/');
  };

  // Avatar URL handling function
  const getAvatarUrl = (avatar) => {
    if (avatar) {
      return avatar.startsWith('http') ? avatar : `${process.env.REACT_APP_API_URL || ''}${avatar}`;
    }
    // Use local default avatar
    return '/images/default-avatar.png';
  };

  return (
    <header style={headerStyle}>
      <div style={containerStyle}>
        <Link to="/" style={logoStyle}>
          <h1 style={logoTitleStyle}>Prometheus Selection</h1>
        </Link>

        <nav style={navStyle}>
          <Link to="/" style={linkStyle}>Home</Link>
          <Link to="/products" style={linkStyle}>Products</Link>

          {isAuthenticated ? (
            <>
              {/* Optimize cart link */}
              <Link to="/cart" style={cartLinkStyle}>
                <span>Cart</span>
                {getCartItemsCount() > 0 && (
                  <span style={cartBadgeStyle}>
                    {getCartItemsCount()}
                  </span>
                )}
              </Link>

              <Link to="/orders" style={linkStyle}>My Orders</Link>

              {/* Profile link - show text and avatar */}
              <Link to="/profile" style={profileLinkStyle}>
                <span style={profileTextStyle}>Profile</span>
                <img
                  src={getAvatarUrl(user?.avatar)}
                  alt="Profile"
                  style={profileAvatarStyle}
                  onError={(e) => {
                    e.target.src = '/images/default-avatar.png';
                  }}
                />
              </Link>

              <button onClick={handleLogout} style={logoutButtonStyle}>
                Logout
              </button>
            </>
          ) : (
            <>
              <Link to="/login" style={linkStyle}>Login</Link>
              <Link to="/register" style={linkStyle}>Register</Link>
            </>
          )}
        </nav>
      </div>
    </header>
  );
};

const headerStyle = {
  backgroundColor: '#ff5722',
  padding: '0.5rem 0',
  color: 'white',
  boxShadow: '0 2px 10px rgba(255, 87, 34, 0.3)',
  position: 'sticky',
  top: 0,
  zIndex: 1000,
  borderBottom: '2px solid #ff8a65',
};

const containerStyle = {
  maxWidth: '1200px',
  margin: '0 auto',
  padding: '0 1rem',
  display: 'flex',
  justifyContent: 'space-between',
  alignItems: 'center',
};

const logoStyle = {
  color: 'white',
  textDecoration: 'none',
};

const logoTitleStyle = {
  fontSize: '1.25rem',
  fontWeight: 'bold',
  margin: 0,
};

const navStyle = {
  display: 'flex',
  alignItems: 'center',
  gap: '1rem',
};

const linkStyle = {
  color: 'white',
  textDecoration: 'none',
  padding: '0.4rem 0.8rem',
  borderRadius: '4px',
  transition: 'all 0.3s ease',
  fontSize: '0.9rem',
  position: 'relative',
  display: 'flex',
  alignItems: 'center',
};

// Cart link style
const cartLinkStyle = {
  ...linkStyle,
  position: 'relative',
  display: 'flex',
  alignItems: 'center',
  gap: '0.3rem',
};

// Cart badge style
const cartBadgeStyle = {
  backgroundColor: '#ffeb3b',
  color: '#333',
  borderRadius: '50%',
  width: '20px',
  height: '20px',
  fontSize: '0.7rem',
  fontWeight: 'bold',
  display: 'flex',
  alignItems: 'center',
  justifyContent: 'center',
  position: 'relative',
  animation: 'pulse 2s infinite',
};

// Profile link style
const profileLinkStyle = {
  display: 'flex',
  alignItems: 'center',
  gap: '0.5rem',
  color: 'white',
  textDecoration: 'none',
  padding: '0.4rem 0.8rem',
  borderRadius: '4px',
  transition: 'all 0.3s ease',
  fontSize: '0.9rem',
};

// Profile text style
const profileTextStyle = {
  fontSize: '0.9rem',
  fontWeight: 'normal',
};

// Profile avatar style
const profileAvatarStyle = {
  width: '28px',
  height: '28px',
  borderRadius: '50%',
  objectFit: 'cover',
  border: '2px solid rgba(255, 255, 255, 0.5)',
  transition: 'all 0.3s ease',
};

const logoutButtonStyle = {
  backgroundColor: 'transparent',
  color: 'white',
  border: '1px solid white',
  padding: '0.4rem 0.8rem',
  borderRadius: '4px',
  cursor: 'pointer',
  transition: 'all 0.3s ease',
  fontSize: '0.9rem',
};

// Add hover effect
Object.assign(linkStyle, {
  ':hover': {
    backgroundColor: 'rgba(255, 255, 255, 0.2)',
    transform: 'translateY(-1px)',
  }
});

Object.assign(cartLinkStyle, {
  ':hover': {
    backgroundColor: 'rgba(255, 255, 255, 0.2)',
    transform: 'translateY(-1px)',
  }
});

Object.assign(profileLinkStyle, {
  ':hover': {
    backgroundColor: 'rgba(255, 255, 255, 0.2)',
    transform: 'translateY(-1px)',
  }
});

Object.assign(profileAvatarStyle, {
  ':hover': {
    border: '2px solid rgba(255, 255, 255, 0.8)',
    transform: 'scale(1.05)',
  }
});

Object.assign(logoutButtonStyle, {
  ':hover': {
    backgroundColor: 'rgba(255, 255, 255, 0.2)',
    transform: 'translateY(-1px)',
  }
});

Object.assign(logoStyle, {
  ':hover': {
    opacity: 0.8,
  }
});

// Add animation style
const styleSheet = document.styleSheets[0];
styleSheet.insertRule(`
  @keyframes pulse {
    0% { transform: scale(1); }
    50% { transform: scale(1.1); }
    100% { transform: scale(1); }
  }
`, styleSheet.cssRules.length);

export default Header;