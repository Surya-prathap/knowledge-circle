import { initials } from '../utils/format'

interface UserAvatarProps {
  name: string
  profilePicture?: string | null
  size?: 'sm' | 'md'
}

/** Shows the user's profile picture, or their initials when no picture exists. */
function UserAvatar({ name, profilePicture, size = 'md' }: UserAvatarProps) {
  const className = `avatar${size === 'sm' ? ' avatar--sm' : ''}`
  if (profilePicture) {
    return (
      <span className={`${className} avatar--photo`} aria-hidden="true">
        <img src={profilePicture} alt="" />
      </span>
    )
  }
  return (
    <span className={className} aria-hidden="true">
      {initials(name)}
    </span>
  )
}

export default UserAvatar
